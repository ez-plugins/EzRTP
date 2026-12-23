package com.skyblockexp.ezrtp.teleport;

import com.skyblockexp.ezrtp.util.HeapHeadroom;
import com.skyblockexp.ezrtp.config.RandomTeleportSettings;
import com.skyblockexp.ezrtp.config.teleport.ChunkLoadingSettings.DestinationPoolSettings;
import com.skyblockexp.ezrtp.platform.PlatformScheduler;
import com.skyblockexp.ezrtp.platform.PlatformTask;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.LongSupplier;

/**
 * Holds safe destinations that were searched before anyone asked for them.
 *
 * <p>There is one pool per world and set of search rules. Every destination is validated again
 * when it is taken, because blocks and claims can change while it waits. Searches with biome
 * filters are left to the biome cache.
 */
public final class DestinationPool {

    /** Loads a chunk without blocking the calling thread where the platform allows it. */
    @FunctionalInterface
    public interface ChunkLoader {
        CompletableFuture<?> load(World world, int chunkX, int chunkZ);
    }

    /** Upper bound on distinct rule sets, so unusual callers cannot grow memory without limit. */
    static final int MAX_POOLS = 8;

    private static final long SEARCH_TIMEOUT_SECONDS = 30L;
    private static final long TICKET_RELEASE_DELAY_TICKS = 100L;

    private final Plugin plugin;
    private final PlatformScheduler scheduler;
    private final BiFunction<World, RandomTeleportSettings, CompletableFuture<Location>> search;
    private final BiPredicate<Location, RandomTeleportSettings> validator;
    private final ChunkLoader chunkLoader;
    private final LongSupplier clock;

    /** Counts since the server started; requests are those a pool could have answered. */
    public record Stats(boolean enabled, int ready, int target, long served, long missed) {}

    private final AtomicLong served = new AtomicLong();
    private final AtomicLong missed = new AtomicLong();

    // Guarded by this.
    private final Map<Key, Pool> pools = new LinkedHashMap<>(16, 0.75f, true);
    private RandomTeleportSettings defaults;
    private PlatformTask refillTask;
    private boolean refilling;
    private int generation;

    DestinationPool(Plugin plugin,
                    PlatformScheduler scheduler,
                    BiFunction<World, RandomTeleportSettings, CompletableFuture<Location>> search,
                    BiPredicate<Location, RandomTeleportSettings> validator,
                    ChunkLoader chunkLoader) {
        this(plugin, scheduler, search, validator, chunkLoader, System::currentTimeMillis);
    }

    DestinationPool(Plugin plugin,
                    PlatformScheduler scheduler,
                    BiFunction<World, RandomTeleportSettings, CompletableFuture<Location>> search,
                    BiPredicate<Location, RandomTeleportSettings> validator,
                    ChunkLoader chunkLoader,
                    LongSupplier clock) {
        this.plugin = plugin;
        this.scheduler = scheduler;
        this.search = search;
        this.validator = validator;
        this.chunkLoader = chunkLoader;
        this.clock = clock;
    }

    /** Drops every stored destination and applies the settings of a (re)load. */
    public synchronized void configure(RandomTeleportSettings newDefaults) {
        clear(true);
        stopRefill();
        this.defaults = newDefaults;
        if (serves(newDefaults)) {
            startRefill(poolSettings(newDefaults).refillIntervalTicks());
        }
    }

    /** Stops refilling. Bukkit removes the plugin's chunk tickets itself on disable. */
    public synchronized void shutdown() {
        stopRefill();
        clear(false);
        defaults = null;
    }

    public boolean serves(RandomTeleportSettings settings) {
        return settings != null
                && poolSettings(settings).enabled()
                && !LocationValidator.hasBiomeFilters(settings);
    }

    /**
     * Takes a stored destination that is still valid. Completes empty when there is none; the
     * pool then starts collecting destinations for these rules.
     */
    public CompletableFuture<Optional<Location>> take(World world, RandomTeleportSettings settings) {
        CompletableFuture<Optional<Location>> result = new CompletableFuture<>();
        if (world == null || !serves(settings)) {
            result.complete(Optional.empty());
            return result;
        }
        synchronized (this) {
            if (refillTask == null) {
                startRefill(poolSettings(settings).refillIntervalTicks());
            }
        }
        takeNext(world, settings, result);
        return result;
    }

    /** Number of destinations currently waiting, over all pools. */
    public synchronized int size() {
        return pools.values().stream().mapToInt(pool -> pool.entries.size()).sum();
    }

    public synchronized Stats stats() {
        int online = plugin.getServer().getOnlinePlayers().size();
        int target = pools.values().stream()
                .mapToInt(pool -> poolSettings(pool.settings).targetSize(online))
                .sum();
        return new Stats(serves(defaults), size(), target, served.get(), missed.get());
    }

    private void takeNext(World world,
                          RandomTeleportSettings settings,
                          CompletableFuture<Optional<Location>> result) {
        Entry entry;
        synchronized (this) {
            Pool pool = poolFor(world, settings);
            dropExpired(pool);
            entry = pool.entries.pollFirst();
        }
        if (entry == null) {
            missed.incrementAndGet();
            result.complete(Optional.empty());
            return;
        }
        int chunkX = entry.chunkX();
        int chunkZ = entry.chunkZ();
        Runnable check = () -> {
            try {
                boolean valid = validator.test(entry.location, settings);
                release(entry);
                if (valid) {
                    served.incrementAndGet();
                    result.complete(Optional.of(entry.location.clone()));
                } else {
                    takeNext(world, settings, result);
                }
            } catch (RuntimeException ex) {
                release(entry);
                missed.incrementAndGet();
                result.complete(Optional.empty());
            }
        };
        scheduler.executeRegion(world, chunkX, chunkZ, () -> {
            if (world.isChunkLoaded(chunkX, chunkZ)) {
                check.run();
                return;
            }
            // Never validate in an unloaded chunk: reading blocks would load it synchronously.
            chunkLoader.load(world, chunkX, chunkZ).whenComplete((chunk, ex) -> {
                if (ex != null) {
                    release(entry);
                    missed.incrementAndGet();
                    result.complete(Optional.empty());
                } else {
                    scheduler.executeRegion(world, chunkX, chunkZ, check);
                }
            });
        });
    }

    /** Runs periodically. Starts at most one search at a time, to limit server load. */
    void refill() {
        Pool target = null;
        World world = null;
        int startedIn;
        synchronized (this) {
            registerDefaults();
            // Expired destinations are released even while idle, to free their chunks.
            pools.values().forEach(this::dropExpired);
            // Searching can generate terrain, so nothing is searched for an empty server.
            int online = plugin.getServer().getOnlinePlayers().size();
            if (refilling || online == 0) {
                return;
            }
            for (Pool pool : pools.values()) {
                DestinationPoolSettings poolSettings = poolSettings(pool.settings);
                World candidate = plugin.getServer().getWorld(pool.worldId);
                if (candidate != null
                        && pool.entries.size() < poolSettings.targetSize(online)
                        && freeMemoryMb() >= poolSettings.minFreeMemoryMb()) {
                    target = pool;
                    world = candidate;
                    break;
                }
            }
            if (target == null) {
                return;
            }
            refilling = true;
            startedIn = generation;
        }
        Pool pool = target;
        World searchWorld = world;
        CompletableFuture<Location> found;
        try {
            found = search.apply(searchWorld, pool.settings);
        } catch (RuntimeException ex) {
            found = CompletableFuture.failedFuture(ex);
        }
        found.orTimeout(SEARCH_TIMEOUT_SECONDS, TimeUnit.SECONDS).whenComplete((location, ex) -> {
            if (ex != null || location == null) {
                finishRefill(startedIn);
                return;
            }
            int chunkX = location.getBlockX() >> 4;
            int chunkZ = location.getBlockZ() >> 4;
            scheduler.executeRegion(searchWorld, chunkX, chunkZ,
                    () -> store(pool, searchWorld, location, startedIn));
        });
    }

    private void store(Pool pool, World world, Location location, int startedIn) {
        synchronized (this) {
            if (startedIn != generation) {
                return;
            }
            refilling = false;
            boolean ticket = false;
            if (poolSettings(pool.settings).keepChunksLoaded()) {
                ticket = addTicket(world, location.getBlockX() >> 4, location.getBlockZ() >> 4);
            }
            pool.entries.addLast(new Entry(world, location.clone(), clock.getAsLong(), ticket));
        }
    }

    private synchronized void finishRefill(int startedIn) {
        if (startedIn == generation) {
            refilling = false;
        }
    }

    private void registerDefaults() {
        if (!serves(defaults) || defaults.isAutoWorld()) {
            return;
        }
        World world = plugin.getServer().getWorld(defaults.getWorldName());
        if (world != null) {
            poolFor(world, defaults);
        }
    }

    private Pool poolFor(World world, RandomTeleportSettings settings) {
        Key key = Key.of(world, settings);
        Pool pool = pools.get(key);
        if (pool == null) {
            pool = new Pool(world.getUID(), settings);
            pools.put(key, pool);
            Iterator<Pool> eldest = pools.values().iterator();
            while (pools.size() > MAX_POOLS) {
                Pool evicted = eldest.next();
                eldest.remove();
                List<Entry> dropped = new ArrayList<>(evicted.entries);
                evicted.entries.clear();
                dropped.forEach(this::release);
            }
        }
        pool.settings = settings;
        return pool;
    }

    private void dropExpired(Pool pool) {
        long maxAgeMillis = TimeUnit.SECONDS.toMillis(poolSettings(pool.settings).maxAgeSeconds());
        while (!pool.entries.isEmpty()
                && clock.getAsLong() - pool.entries.peekFirst().createdAt > maxAgeMillis) {
            release(pool.entries.pollFirst());
        }
    }

    private void clear(boolean releaseTickets) {
        List<Entry> dropped = new ArrayList<>();
        pools.values().forEach(pool -> dropped.addAll(pool.entries));
        pools.clear();
        generation++;
        refilling = false;
        if (releaseTickets) {
            dropped.forEach(this::release);
        }
    }

    private void startRefill(long intervalTicks) {
        refillTask = scheduler.scheduleRepeating(this::refill, intervalTicks, intervalTicks);
    }

    private void stopRefill() {
        if (refillTask != null) {
            refillTask.cancel();
            refillTask = null;
        }
    }

    private boolean addTicket(World world, int chunkX, int chunkZ) {
        try {
            world.addPluginChunkTicket(chunkX, chunkZ, plugin);
            return true;
        } catch (NoSuchMethodError | UnsupportedOperationException ex) {
            return false;
        }
    }

    /** Releases the chunk ticket a little later, so a teleport in progress still finds the chunk. */
    private void release(Entry entry) {
        if (!entry.ticket) {
            return;
        }
        int chunkX = entry.chunkX();
        int chunkZ = entry.chunkZ();
        scheduler.executeRegionDelayed(entry.world, chunkX, chunkZ, () -> {
            synchronized (this) {
                boolean stillNeeded = pools.values().stream()
                        .flatMap(pool -> pool.entries.stream())
                        .anyMatch(other -> other.ticket && other.world.equals(entry.world)
                                && other.chunkX() == chunkX && other.chunkZ() == chunkZ);
                if (!stillNeeded) {
                    entry.world.removePluginChunkTicket(chunkX, chunkZ, plugin);
                }
            }
        }, TICKET_RELEASE_DELAY_TICKS);
    }

    private static DestinationPoolSettings poolSettings(RandomTeleportSettings settings) {
        return settings.getChunkLoadingSettings().getDestinationPool();
    }

    private static long freeMemoryMb() {
        return HeapHeadroom.availableBytes() / (1024L * 1024L);
    }

    /** Everything that decides whether a destination is acceptable for a request. */
    private record Key(UUID world, int centerX, int centerZ, int minRadius, int maxRadius,
                       boolean worldBorder, Integer minY, Integer maxY, Object unsafeBlocks,
                       Object pattern, Object protection, Object safety) {

        static Key of(World world, RandomTeleportSettings settings) {
            return new Key(world.getUID(), settings.getCenterX(), settings.getCenterZ(),
                    settings.getMinimumRadius(), settings.getMaximumRadius(),
                    settings.useWorldBorderRadius(), settings.getMinY(), settings.getMaxY(),
                    settings.getUnsafeBlocks(), settings.getSearchPattern(),
                    settings.getProtectionSettings(), settings.getSafetySettings());
        }
    }

    private static final class Pool {
        private final UUID worldId;
        private final Deque<Entry> entries = new ArrayDeque<>();
        private RandomTeleportSettings settings;

        private Pool(UUID worldId, RandomTeleportSettings settings) {
            this.worldId = worldId;
            this.settings = settings;
        }
    }

    private record Entry(World world, Location location, long createdAt, boolean ticket) {
        int chunkX() {
            return location.getBlockX() >> 4;
        }

        int chunkZ() {
            return location.getBlockZ() >> 4;
        }
    }
}
