package com.skyblockexp.ezrtp.mod;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.NoiseBiomeResolver;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Runs teleport requests from the server tick. Chunks are requested with a ticket and polled, so
 * generating terrain never stalls the game.
 */
public final class RtpManager {

    private static final Logger LOGGER = LoggerFactory.getLogger("EzRTP");
    private static final TicketType SEARCH_TICKET = new TicketType(0L, TicketType.FLAG_LOADING);
    private static final int TICKS_PER_SECOND = 20;
    private static final int BIOME_SAMPLES_PER_TICK = 256;
    private static final int MAX_BIOME_SAMPLES = 20_000;
    private static final double MOVE_TOLERANCE_SQUARED = 0.25;

    private final Path configFile;
    private final Random random = new Random();
    private final Trails trails = new Trails();
    private final Map<UUID, Request> requests = new HashMap<>();
    private final Map<UUID, Long> cooldownUntil = new HashMap<>();
    private final Map<UUID, Origin> origins = new HashMap<>();
    private ModConfig config = new ModConfig();

    private record Origin(ResourceKey<Level> dimension, Vec3 position, float yaw, float pitch) {}

    private static final class Request {
        ResourceKey<Level> dimension;
        Predicate<Holder<Biome>> biome;
        String biomeName;
        Vec3 startPosition;
        float startHealth;
        int countdownTicks;
        long animationTicks;
        int searchTicks;
        int attempts;
        int biomeSamples;
        RandomPoint candidate;
    }

    public RtpManager(Path configFile) {
        this.configFile = configFile;
    }

    public ModConfig config() {
        return config;
    }

    public boolean isPending(UUID player) {
        return requests.containsKey(player);
    }

    /** Lets the player teleport again straight away. */
    public void clearCooldown(UUID player) {
        cooldownUntil.remove(player);
    }

    /** Re-reads the config file and keeps the current settings when it is broken. */
    public boolean reload() {
        try {
            config = ModConfig.load(configFile);
            return true;
        } catch (IOException ex) {
            LOGGER.warn("Keeping the current settings: {}", ex.getMessage());
            return false;
        }
    }

    public void start(ServerPlayer player, Predicate<Holder<Biome>> biome, String biomeName) {
        UUID id = player.getUUID();
        if (requests.containsKey(id)) {
            player.sendSystemMessage(Messages.chat("busy"));
            return;
        }
        long now = player.level().getServer().getTickCount();
        long remaining = cooldownUntil.getOrDefault(id, 0L) - now;
        if (remaining > 0) {
            long seconds = (remaining + TICKS_PER_SECOND - 1) / TICKS_PER_SECOND;
            player.sendSystemMessage(Messages.chat("cooldown", seconds));
            return;
        }
        Request request = new Request();
        request.dimension = player.level().dimension();
        request.biome = biome;
        request.biomeName = biomeName;
        request.startPosition = player.position();
        request.startHealth = player.getHealth();
        request.countdownTicks = config.countdownSeconds * TICKS_PER_SECOND;
        requests.put(id, request);
        if (request.countdownTicks == 0) {
            player.sendSystemMessage(Messages.chat("searching"));
        }
    }

    public void cancel(ServerPlayer player) {
        Request request = requests.remove(player.getUUID());
        if (request != null) {
            release(player.level().getServer(), request);
        }
        if (request != null) {
            clearOverlay(player);
        }
        player.sendSystemMessage(Messages.chat(request != null ? "cancelled" : "nothing_to_cancel"));
    }

    /** Returns the player to where they stood before the last random teleport. */
    public void back(ServerPlayer player) {
        Origin origin = origins.get(player.getUUID());
        ServerLevel level =
                origin == null ? null : player.level().getServer().getLevel(origin.dimension());
        if (level == null) {
            player.sendSystemMessage(Messages.chat("no_back"));
            return;
        }
        Request pending = requests.remove(player.getUUID());
        if (pending != null) {
            release(level.getServer(), pending);
        }
        origins.remove(player.getUUID());
        move(player, level, origin.position(), origin.yaw(), origin.pitch());
        player.sendSystemMessage(Messages.chat("returned"));
    }

    public void tick(MinecraftServer server) {
        trails.tick(config.trails.landing);
        Iterator<Map.Entry<UUID, Request>> iterator = requests.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, Request> entry = iterator.next();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (!advance(server, player, entry.getValue())) {
                release(server, entry.getValue());
                iterator.remove();
            }
        }
    }

    /** Forgets everything that belongs to the world being closed. */
    public void clear(MinecraftServer server) {
        trails.clear();
        requests.values().forEach(request -> release(server, request));
        requests.clear();
        cooldownUntil.clear();
        origins.clear();
    }

    /** One tick of a request. Returns false once it is finished. */
    private boolean advance(MinecraftServer server, ServerPlayer player, Request request) {
        if (player == null) {
            return false;
        }
        if (!player.isAlive() || !player.level().dimension().equals(request.dimension)) {
            player.sendSystemMessage(Messages.chat("cancelled"));
            return false;
        }
        ServerLevel level = server.getLevel(request.dimension);
        trails.loading(player, config.trails.loading, request.animationTicks++);
        if (request.countdownTicks > 0) {
            return countDown(player, request);
        }
        if (++request.searchTicks > config.searchTimeoutSeconds * TICKS_PER_SECOND) {
            return fail(player, request);
        }
        if (request.candidate == null) {
            return pickCandidate(level, player, request);
        }
        return tryCandidate(level, player, request);
    }

    private boolean countDown(ServerPlayer player, Request request) {
        if (player.position().distanceToSqr(request.startPosition) > MOVE_TOLERANCE_SQUARED) {
            clearOverlay(player);
            player.sendSystemMessage(Messages.chat("cancelled_moved"));
            return false;
        }
        if (player.getHealth() < request.startHealth) {
            clearOverlay(player);
            player.sendSystemMessage(Messages.chat("cancelled_damage"));
            return false;
        }
        if (request.countdownTicks % TICKS_PER_SECOND == 0) {
            player.sendOverlayMessage(
                    Messages.of("countdown", request.countdownTicks / TICKS_PER_SECOND));
        }
        if (--request.countdownTicks == 0) {
            player.sendOverlayMessage(Messages.of("searching"));
        }
        return true;
    }

    /** Removes the countdown or search text above the hotbar, which would otherwise linger. */
    private static void clearOverlay(ServerPlayer player) {
        player.sendOverlayMessage(Component.empty());
    }

    /** Draws points until one is worth loading, then asks for its chunk. */
    private boolean pickCandidate(ServerLevel level, ServerPlayer player, Request request) {
        ModConfig.Area area = config.areaFor(request.dimension.identifier().toString());
        int centerX = 0;
        int centerZ = 0;
        if (area.center.equalsIgnoreCase("player")) {
            centerX = (int) Math.floor(request.startPosition.x);
            centerZ = (int) Math.floor(request.startPosition.z);
        } else if (area.center.equalsIgnoreCase("world_spawn")
                && level.getRespawnData().dimension().equals(request.dimension)) {
            centerX = level.getRespawnData().pos().getX();
            centerZ = level.getRespawnData().pos().getZ();
        }

        ServerChunkCache chunks = level.getChunkSource();
        NoiseBiomeResolver biomes =
                request.biome == null
                        ? null
                        : chunks.getGenerator().getBiomeSource().createCachingResolver(chunks.randomState());
        // Biomes come from the world generator, so no terrain is created for rejected points.
        int sampleY = QuartPos.fromBlock(level.getSeaLevel());

        for (int sample = 0; sample < BIOME_SAMPLES_PER_TICK; sample++) {
            if (request.attempts >= config.maxAttempts || request.biomeSamples >= MAX_BIOME_SAMPLES) {
                return fail(player, request);
            }
            RandomPoint point =
                    RandomPoint.inRing(random, centerX, centerZ, area.minRadius, area.maxRadius);
            if (!level.getWorldBorder().isWithinBounds(new BlockPos(point.x(), 0, point.z()))) {
                request.attempts++;
                continue;
            }
            if (biomes != null) {
                request.biomeSamples++;
                Holder<Biome> found =
                        biomes.getNoiseBiome(
                                QuartPos.fromBlock(point.x()), sampleY, QuartPos.fromBlock(point.z()));
                if (!request.biome.test(found)) {
                    continue;
                }
            }
            request.attempts++;
            request.candidate = point;
            chunks.addTicketWithRadius(SEARCH_TICKET, chunkOf(point), 0);
            break;
        }
        return true;
    }

    private boolean tryCandidate(ServerLevel level, ServerPlayer player, Request request) {
        ChunkPos position = chunkOf(request.candidate);
        LevelChunk chunk = level.getChunkSource().getChunkNow(position.x(), position.z());
        if (chunk == null) {
            return true;
        }
        BlockPos feet = findFooting(level, chunk, request.candidate);
        if (feet == null || (request.biome != null && !request.biome.test(level.getBiome(feet)))) {
            release(level.getServer(), request);
            return true;
        }

        Origin origin =
                new Origin(request.dimension, player.position(), player.getYRot(), player.getXRot());
        move(player, level, Vec3.atBottomCenterOf(feet), player.getYRot(), player.getXRot());
        clearOverlay(player);
        origins.put(player.getUUID(), origin);
        trails.startLanding(player, level, Vec3.atBottomCenterOf(feet), config.trails.landing);
        cooldownUntil.put(
                player.getUUID(),
                level.getServer().getTickCount() + (long) config.cooldownSeconds * TICKS_PER_SECOND);
        player.sendSystemMessage(
                Messages.chat("teleported", feet.getX(), feet.getY(), feet.getZ()));
        return false;
    }

    /** The safe place in this column, or null. */
    private BlockPos findFooting(ServerLevel level, LevelChunk chunk, RandomPoint point) {
        SafetyCheck safety = new SafetyCheck(unsafeBlocks(), config.rejectLeaves);
        BlockPos.MutableBlockPos feet = new BlockPos.MutableBlockPos(point.x(), 0, point.z());
        if (!level.dimensionType().hasCeiling()) {
            int top =
                    chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, point.x() & 15, point.z() & 15);
            feet.setY(top + 1);
            return safety.isSafe(level, feet) ? feet.immutable() : null;
        }
        // Under a ceiling the heightmap points at the roof, so scan down from below it.
        int highest = level.getMinY() + level.dimensionType().logicalHeight() - 3;
        for (int y = highest; y > level.getMinY(); y--) {
            feet.setY(y);
            if (safety.isSafe(level, feet)) {
                return feet.immutable();
            }
        }
        return null;
    }

    private Set<String> unsafeBlocks() {
        return new HashSet<>(config.unsafeBlocks);
    }

    private boolean fail(ServerPlayer player, Request request) {
        player.sendSystemMessage(
                request.biome == null
                        ? Messages.chat("failed")
                        : Messages.chat("failed_biome", request.biomeName));
        return false;
    }

    private void release(MinecraftServer server, Request request) {
        if (request.candidate == null) {
            return;
        }
        ServerLevel level = server.getLevel(request.dimension);
        if (level != null) {
            level.getChunkSource()
                    .removeTicketWithRadius(SEARCH_TICKET, chunkOf(request.candidate), 0);
        }
        request.candidate = null;
    }

    private static ChunkPos chunkOf(RandomPoint point) {
        return new ChunkPos(point.x() >> 4, point.z() >> 4);
    }

    private static void move(
            ServerPlayer player, ServerLevel level, Vec3 to, float yaw, float pitch) {
        player.stopRiding();
        player.teleportTo(level, to.x, to.y, to.z, Set.of(), yaw, pitch, true);
        player.resetFallDistance();
    }
}
