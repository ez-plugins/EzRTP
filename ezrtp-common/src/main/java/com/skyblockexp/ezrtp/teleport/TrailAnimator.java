package com.skyblockexp.ezrtp.teleport;

import com.skyblockexp.ezrtp.config.effects.TrailAnimationSettings;
import com.skyblockexp.ezrtp.effects.TrailShapes;
import com.skyblockexp.ezrtp.platform.PlatformScheduler;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;

/** Plays the trail animations, each frame on the thread that owns the player's region. */
final class TrailAnimator {

    private static final long FRAME_TICKS = TrailShapes.LOADING_FRAME_TICKS;
    /** Players beyond this many wait without a trail, so a long queue stays cheap. */
    static final int MAX_LOADING_TRAILS = 32;

    /** Stops a loading trail whose teleport never reported back. */
    private static final long MAX_LOADING_TICKS = 20L * 60 * 5;

    private final PlatformScheduler scheduler;
    private final Map<UUID, Object> loading = new ConcurrentHashMap<>();

    TrailAnimator(PlatformScheduler scheduler) {
        this.scheduler = scheduler;
    }

    void startLoading(Player player, TrailAnimationSettings settings) {
        if (settings == null || !settings.getLoading().enabled() || isHidden(player)) {
            return;
        }
        if (loading.size() >= MAX_LOADING_TRAILS && !loading.containsKey(player.getUniqueId())) {
            return;
        }
        Object run = new Object();
        loading.put(player.getUniqueId(), run);
        loadingFrame(player, settings.getLoading(), run, 0L);
    }

    void stopLoading(UUID playerId) {
        loading.remove(playerId);
    }

    void playLanding(Player player, Location destination, TrailAnimationSettings settings) {
        if (settings == null || !settings.getLanding().enabled() || isHidden(player)) {
            return;
        }
        TrailAnimationSettings.Trail trail = settings.getLanding();
        // The client is still loading the new terrain right after a teleport.
        landingFrame(destination.clone(), trail, 0, FRAME_TICKS + trail.delayTicks());
    }

    void shutdown() {
        loading.clear();
    }

    private void loadingFrame(
            Player player, TrailAnimationSettings.Trail trail, Object run, long tick) {
        if (loading.get(player.getUniqueId()) != run) {
            return;
        }
        if (!player.isOnline() || tick > MAX_LOADING_TICKS) {
            loading.remove(player.getUniqueId(), run);
            return;
        }
        Location feet = player.getLocation();
        spawn(
                feet,
                trail.particle(),
                TrailShapes.loading(
                        tick + FRAME_TICKS - 1, trail.strands(), trail.radius(), trail.height()));
        later(feet, () -> loadingFrame(player, trail, run, tick + FRAME_TICKS), FRAME_TICKS);
    }

    private void landingFrame(
            Location center, TrailAnimationSettings.Trail trail, int tick, long delay) {
        if (tick >= trail.durationTicks()) {
            return;
        }
        later(
                center,
                () -> {
                    spawn(
                            center,
                            trail.particle(),
                            TrailShapes.landing(tick, trail.durationTicks(), trail.radius()));
                    landingFrame(center, trail, tick + (int) FRAME_TICKS, FRAME_TICKS);
                },
                delay);
    }

    private void later(Location location, Runnable task, long delay) {
        World world = location.getWorld();
        if (world != null) {
            scheduler.executeRegionDelayed(
                    world, location.getBlockX() >> 4, location.getBlockZ() >> 4, task, delay);
        }
    }

    private static void spawn(Location base, Particle particle, List<TrailShapes.Point> points) {
        World world = base.getWorld();
        if (world == null) {
            return;
        }
        // Called directly: ParticleCompat looks the method up by reflection on every call.
        for (TrailShapes.Point point : points) {
            world.spawnParticle(
                    particle,
                    base.getX() + point.x(),
                    base.getY() + point.y(),
                    base.getZ() + point.z(),
                    1,
                    0,
                    0,
                    0,
                    0);
        }
    }

    private static boolean isHidden(Player player) {
        return player.getGameMode() == GameMode.SPECTATOR;
    }
}
