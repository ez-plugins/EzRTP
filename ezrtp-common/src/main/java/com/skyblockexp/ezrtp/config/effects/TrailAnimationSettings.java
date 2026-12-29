package com.skyblockexp.ezrtp.config.effects;

import java.util.Locale;
import java.util.logging.Logger;
import org.bukkit.Particle;
import org.bukkit.configuration.ConfigurationSection;

/** The {@code trail-animations} section: one trail while searching, one on arrival. */
public final class TrailAnimationSettings {

    /** Settings of one trail. {@code strands} and {@code height} only apply while loading. */
    public record Trail(
            boolean enabled,
            Particle particle,
            int strands,
            double radius,
            double height,
            int durationTicks,
            int delayTicks) {}

    private final Trail loading;
    private final Trail landing;

    private TrailAnimationSettings(Trail loading, Trail landing) {
        this.loading = loading;
        this.landing = landing;
    }

    public Trail getLoading() {
        return loading;
    }

    public Trail getLanding() {
        return landing;
    }

    /** Both trails off, so configs written before trails existed look the same as before. */
    public static TrailAnimationSettings disabled() {
        return new TrailAnimationSettings(
                new Trail(false, Particle.END_ROD, 3, 0.9, 2.0, 0, 0),
                new Trail(false, Particle.END_ROD, 0, 2.5, 0.0, 30, 40));
    }

    public static TrailAnimationSettings fromConfiguration(
            ConfigurationSection section, Logger logger, TrailAnimationSettings fallback) {
        TrailAnimationSettings base = fallback != null ? fallback : disabled();
        if (section == null) {
            return base;
        }
        return new TrailAnimationSettings(
                read(section.getConfigurationSection("loading"), logger, base.loading),
                read(section.getConfigurationSection("landing"), logger, base.landing));
    }

    private static Trail read(ConfigurationSection section, Logger logger, Trail base) {
        if (section == null) {
            return base;
        }
        return new Trail(
                section.getBoolean("enabled", base.enabled()),
                particle(section.getString("particle"), logger, base.particle()),
                clamp(section.getInt("strands", base.strands()), 1, 6),
                clamp(section.getDouble("radius", base.radius()), 0.1, 8.0),
                clamp(section.getDouble("height", base.height()), 0.1, 5.0),
                clamp(section.getInt("duration-ticks", base.durationTicks()), 1, 100),
                clamp(section.getInt("delay-ticks", base.delayTicks()), 0, 200));
    }

    private static Particle particle(String name, Logger logger, Particle fallback) {
        if (name == null) {
            return fallback;
        }
        try {
            Particle particle = Particle.valueOf(name.trim().toUpperCase(Locale.ROOT));
            // Particles such as DUST need extra data that this section does not provide.
            if (particle.getDataType() == Void.class) {
                return particle;
            }
        } catch (IllegalArgumentException ex) {
            // Reported below together with particles that need data.
        }
        if (logger != null) {
            logger.warning("Unsupported trail particle: " + name);
        }
        return fallback;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
