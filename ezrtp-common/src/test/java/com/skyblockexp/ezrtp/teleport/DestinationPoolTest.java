package com.skyblockexp.ezrtp.teleport;

import com.skyblockexp.ezrtp.config.RandomTeleportSettings;
import com.skyblockexp.ezrtp.config.teleport.ChunkLoadingSettings.DestinationPoolSettings;
import com.skyblockexp.ezrtp.platform.PlatformScheduler;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DestinationPoolTest {

    private final Plugin plugin = mock(Plugin.class);
    private final PlatformScheduler scheduler = mock(PlatformScheduler.class);
    private final World world = mock(World.class);
    private final AtomicBoolean safe = new AtomicBoolean(true);
    private final AtomicBoolean chunkLoaded = new AtomicBoolean(true);
    private final AtomicLong now = new AtomicLong(1_000L);
    private final AtomicInteger searches = new AtomicInteger();
    private final AtomicInteger chunkLoads = new AtomicInteger();
    private final List<Player> online = new ArrayList<>();
    private DestinationPool pool;

    @BeforeEach
    void setUp() {
        UUID id = UUID.randomUUID();
        Server server = mock(Server.class);
        when(plugin.getServer()).thenReturn(server);
        online.add(mock(Player.class));
        doReturn(online).when(server).getOnlinePlayers();
        when(plugin.getLogger()).thenReturn(Logger.getAnonymousLogger());
        when(server.getWorld(id)).thenReturn(world);
        when(world.getUID()).thenReturn(id);
        when(world.isChunkLoaded(anyInt(), anyInt())).thenAnswer(call -> chunkLoaded.get());
        doAnswer(call -> {
            call.<Runnable>getArgument(3).run();
            return null;
        }).when(scheduler).executeRegion(any(), anyInt(), anyInt(), any());
        doAnswer(call -> {
            call.<Runnable>getArgument(3).run();
            return null;
        }).when(scheduler).executeRegionDelayed(any(), anyInt(), anyInt(), any(), anyLong());
        when(scheduler.scheduleRepeating(any(), anyLong(), anyLong())).thenReturn(() -> { });
        pool = new DestinationPool(plugin, scheduler,
                (searchWorld, settings) -> CompletableFuture.completedFuture(
                        new Location(searchWorld, 100 * searches.incrementAndGet(), 70, 0)),
                (location, settings) -> safe.get(),
                (loadWorld, x, z) -> {
                    chunkLoads.incrementAndGet();
                    return CompletableFuture.completedFuture(null);
                },
                now::get);
    }

    @Test
    void disabledByDefaultAndNeverSearches() {
        RandomTeleportSettings settings = settings("radius:\n  max: 500\n");

        assertFalse(pool.serves(settings));
        assertTrue(pool.take(world, settings).join().isEmpty());
        pool.refill();
        assertEquals(0, searches.get());
    }

    @Test
    void refillsUpToSizeAndHandsOutEachDestinationOnce() {
        RandomTeleportSettings settings = enabled(2);
        assertTrue(pool.take(world, settings).join().isEmpty());

        pool.refill();
        pool.refill();
        pool.refill();

        assertEquals(2, pool.size());
        assertEquals(2, searches.get());
        assertEquals(100, pool.take(world, settings).join().orElseThrow().getBlockX());
        assertEquals(200, pool.take(world, settings).join().orElseThrow().getBlockX());
        assertTrue(pool.take(world, settings).join().isEmpty());
        verify(world).addPluginChunkTicket(6, 0, plugin);
        verify(world).removePluginChunkTicket(6, 0, plugin);
    }

    @Test
    void countsServedAndMissedRequests() {
        RandomTeleportSettings settings = enabled(2);
        pool.take(world, settings);
        pool.refill();
        pool.take(world, settings);

        DestinationPool.Stats stats = pool.stats();

        assertEquals(1, stats.served());
        assertEquals(1, stats.missed());
        assertEquals(0, stats.ready());
        assertEquals(2, stats.target());
    }

    @Test
    void dropsDestinationsThatBecameUnsafe() {
        RandomTeleportSettings settings = enabled(2);
        pool.take(world, settings);
        pool.refill();
        pool.refill();
        safe.set(false);

        assertTrue(pool.take(world, settings).join().isEmpty());
        assertEquals(0, pool.size());
    }

    @Test
    void dropsExpiredDestinations() {
        RandomTeleportSettings settings = enabled(1);
        pool.take(world, settings);
        pool.refill();
        now.addAndGet(601_000L);

        assertTrue(pool.take(world, settings).join().isEmpty());
    }

    @Test
    void loadsAnUnloadedChunkBeforeValidating() {
        RandomTeleportSettings settings = enabled(1);
        pool.take(world, settings);
        pool.refill();
        chunkLoaded.set(false);

        assertTrue(pool.take(world, settings).join().isPresent());
        assertEquals(1, chunkLoads.get());
    }

    @Test
    void doesNotShareDestinationsBetweenDifferentRadii() {
        pool.take(world, enabled(1));
        pool.refill();

        assertTrue(pool.take(world, enabled(1, 900)).join().isEmpty());
        assertEquals(1, pool.size());
    }

    @Test
    void biomeFilteredSearchesAreNotPooled() {
        assertFalse(pool.serves(settings("""
                biomes:
                  include: [PLAINS]
                chunk-loading:
                  destination-pool:
                    enabled: true
                """)));
    }

    @Test
    void doesNotSearchWhileNobodyIsOnline() {
        RandomTeleportSettings settings = enabled(2);
        pool.take(world, settings);
        online.clear();

        pool.refill();

        assertEquals(0, searches.get());
    }

    @Test
    void releasesExpiredDestinationsWhileIdleWithoutReplacingThem() {
        pool.take(world, enabled(1));
        pool.refill();
        online.clear();
        now.addAndGet(601_000L);

        pool.refill();

        assertEquals(0, pool.size());
        assertEquals(1, searches.get());
        verify(world).removePluginChunkTicket(6, 0, plugin);
    }

    @Test
    void autoSizeGrowsWithOnlinePlayersUpToTheMaximum() {
        DestinationPoolSettings auto = settings("chunk-loading:\n  destination-pool:\n    size: auto\n")
                .getChunkLoadingSettings().getDestinationPool();

        assertEquals(5, auto.targetSize(1));
        assertEquals(10, auto.targetSize(10));
        assertEquals(20, auto.targetSize(500));
    }

    @Test
    void autoSizeKeepsReadyDestinationsWhenPlayersLeave() {
        for (int i = 0; i < 19; i++) {
            online.add(mock(Player.class));
        }
        RandomTeleportSettings settings = autoSettings();
        pool.take(world, settings);
        for (int i = 0; i < 6; i++) {
            pool.refill();
        }
        assertEquals(4, pool.size());

        online.subList(1, online.size()).clear();
        pool.refill();

        assertEquals(4, pool.size());
        assertEquals(4, searches.get());
    }

    private RandomTeleportSettings autoSettings() {
        return settings("chunk-loading:\n  destination-pool:\n    enabled: true\n    size: auto\n"
                + "    min-free-memory-mb: 0\n    auto:\n      min: 2\n      players-per-extra: 10\n");
    }

    @Test
    void reloadEmptiesThePool() {
        RandomTeleportSettings settings = enabled(1);
        pool.take(world, settings);
        pool.refill();

        pool.configure(settings("radius:\n  max: 500\n"));

        assertEquals(0, pool.size());
    }

    private RandomTeleportSettings enabled(int size) {
        return enabled(size, 500);
    }

    private RandomTeleportSettings enabled(int size, int maxRadius) {
        return settings("radius:\n  max: " + maxRadius + "\n"
                + "chunk-loading:\n  destination-pool:\n    enabled: true\n    size: " + size + "\n"
                + "    min-free-memory-mb: 0\n");
    }

    private RandomTeleportSettings settings(String yaml) {
        YamlConfiguration configuration = new YamlConfiguration();
        try {
            configuration.loadFromString("world: world\n" + yaml);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
        return RandomTeleportSettings.fromConfiguration(configuration, Logger.getAnonymousLogger());
    }
}
