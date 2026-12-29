package com.skyblockexp.ezrtp.mod;

import com.skyblockexp.ezrtp.effects.TrailShapes;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Draws the trail animations: one while a teleport is pending, one on arrival. */
final class Trails {

    private static final class Landing {
        final ServerLevel level;
        final Vec3 center;
        int tick;

        Landing(ServerLevel level, Vec3 center, int delay) {
            this.tick = -delay;
            this.level = level;
            this.center = center;
        }
    }

    private final List<Landing> landings = new ArrayList<>();

    void loading(ServerPlayer player, ModConfig.Trail trail, long tick) {
        if (!trail.enabled
                || player.isSpectator()
                || tick % TrailShapes.LOADING_FRAME_TICKS != 0) {
            return;
        }
        spawn(
                (ServerLevel) player.level(),
                player.position(),
                particle(trail.particle),
                TrailShapes.loading(
                        tick + TrailShapes.LOADING_FRAME_TICKS - 1,
                        trail.strands,
                        trail.radius,
                        trail.height));
    }

    void startLanding(ServerPlayer player, ServerLevel level, Vec3 center, ModConfig.Trail trail) {
        if (trail.enabled && !player.isSpectator()) {
            landings.add(new Landing(level, center, trail.delayTicks));
        }
    }

    void tick(ModConfig.Trail trail) {
        Iterator<Landing> iterator = landings.iterator();
        while (iterator.hasNext()) {
            Landing landing = iterator.next();
            // Every second tick is enough for the ring to read as movement.
            if (landing.tick >= 0 && landing.tick % 2 == 0) {
                spawn(
                        landing.level,
                        landing.center,
                        particle(trail.particle),
                        TrailShapes.landing(landing.tick, trail.durationTicks, trail.radius));
            }
            if (++landing.tick >= trail.durationTicks) {
                iterator.remove();
            }
        }
    }

    void clear() {
        landings.clear();
    }

    /** The named particle, or end rod when it is unknown or needs extra data. */
    static SimpleParticleType particle(String name) {
        Identifier id = name == null ? null : Identifier.tryParse(name);
        if (id != null
                && BuiltInRegistries.PARTICLE_TYPE.getValue(id) instanceof SimpleParticleType simple) {
            return simple;
        }
        return ParticleTypes.END_ROD;
    }

    private static void spawn(
            ServerLevel level,
            Vec3 base,
            SimpleParticleType particle,
            List<TrailShapes.Point> points) {
        for (TrailShapes.Point point : points) {
            level.sendParticles(
                    particle,
                    base.x + point.x(),
                    base.y + point.y(),
                    base.z + point.z(),
                    1,
                    0,
                    0,
                    0,
                    0);
        }
    }
}
