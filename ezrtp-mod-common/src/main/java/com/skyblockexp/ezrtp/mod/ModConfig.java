package com.skyblockexp.ezrtp.mod;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Settings stored in {@code config/ezrtp.json}. */
public final class ModConfig {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** Key of the area used for dimensions without their own entry. */
    public static final String DEFAULT_AREA = "default";

    public int countdownSeconds = 3;
    public int cooldownSeconds = 30;
    public int maxAttempts = 32;
    public int searchTimeoutSeconds = 30;
    public boolean rejectLeaves = true;
    public List<String> unsafeBlocks =
            new ArrayList<>(
                    List.of(
                            "minecraft:lava",
                            "minecraft:fire",
                            "minecraft:soul_fire",
                            "minecraft:magma_block",
                            "minecraft:cactus",
                            "minecraft:campfire",
                            "minecraft:soul_campfire",
                            "minecraft:sweet_berry_bush",
                            "minecraft:powder_snow",
                            "minecraft:wither_rose",
                            "minecraft:pointed_dripstone"));
    public Map<String, Area> dimensions = defaultDimensions();

    public Trails trails = new Trails();

    /** The two teleport animations. */
    public static final class Trails {
        public Trail loading = new Trail(3, 0.9, 2.0, 0, 0);
        public Trail landing = new Trail(0, 2.5, 0.0, 30, 40);
    }

    /** One animation. {@code strands} and {@code height} only apply while loading. */
    public static final class Trail {
        public boolean enabled = true;
        public String particle = "minecraft:electric_spark";
        public int strands;
        public double radius;
        public double height;
        public int durationTicks;
        /** Wait before playing, so the new terrain has loaded. Negative means the default. */
        public int delayTicks = -1;

        public Trail() {}

        public Trail(
                int strands, double radius, double height, int durationTicks, int delayTicks) {
            this.strands = strands;
            this.radius = radius;
            this.height = height;
            this.durationTicks = durationTicks;
            this.delayTicks = delayTicks;
        }
    }

    /** Where destinations may be picked in one dimension. */
    public static final class Area {
        /** {@code world_spawn}, {@code player} or {@code origin}. */
        public String center = "world_spawn";

        public int minRadius = 500;
        public int maxRadius = 5000;

        public Area() {}

        public Area(String center, int minRadius, int maxRadius) {
            this.center = center;
            this.minRadius = minRadius;
            this.maxRadius = maxRadius;
        }
    }

    private static Map<String, Area> defaultDimensions() {
        Map<String, Area> areas = new LinkedHashMap<>();
        areas.put(DEFAULT_AREA, new Area("world_spawn", 500, 5000));
        areas.put("minecraft:the_nether", new Area("origin", 100, 1000));
        // The outer End islands start about 1000 blocks out.
        areas.put("minecraft:the_end", new Area("origin", 1000, 3000));
        return areas;
    }

    public Area areaFor(String dimension) {
        Area area = dimensions.get(dimension);
        if (area == null) {
            area = dimensions.get(DEFAULT_AREA);
        }
        return area != null ? area : new Area();
    }

    /** Replaces missing or out-of-range values with usable ones. */
    ModConfig sanitize() {
        ModConfig defaults = new ModConfig();
        countdownSeconds = Math.max(0, countdownSeconds);
        cooldownSeconds = Math.max(0, cooldownSeconds);
        maxAttempts = Math.max(1, maxAttempts);
        searchTimeoutSeconds = Math.max(5, searchTimeoutSeconds);
        if (unsafeBlocks == null) {
            unsafeBlocks = defaults.unsafeBlocks;
        }
        if (dimensions == null) {
            dimensions = defaults.dimensions;
        }
        sanitizeTrails(defaults);
        dimensions.values().removeIf(area -> area == null);
        for (Area area : dimensions.values()) {
            area.minRadius = Math.max(0, area.minRadius);
            area.maxRadius = Math.max(area.minRadius + 1, area.maxRadius);
            if (area.center == null) {
                area.center = "world_spawn";
            }
        }
        return this;
    }

    /** A partly written trail keeps the defaults for what it leaves at zero. */
    private void sanitizeTrails(ModConfig defaults) {
        if (trails == null) {
            trails = defaults.trails;
        }
        trails.loading = sanitize(trails.loading, defaults.trails.loading);
        trails.landing = sanitize(trails.landing, defaults.trails.landing);
    }

    private static Trail sanitize(Trail trail, Trail fallback) {
        if (trail == null) {
            return fallback;
        }
        trail.strands = Math.min(6, trail.strands > 0 ? trail.strands : fallback.strands);
        trail.radius = Math.min(8, trail.radius > 0 ? trail.radius : fallback.radius);
        trail.height = Math.min(5, trail.height > 0 ? trail.height : fallback.height);
        trail.durationTicks =
                Math.min(100, trail.durationTicks > 0 ? trail.durationTicks : fallback.durationTicks);
        trail.delayTicks =
                Math.min(200, trail.delayTicks >= 0 ? trail.delayTicks : fallback.delayTicks);
        return trail;
    }

    /**
     * Reads the file, writing the defaults first when it does not exist. A file that cannot be
     * parsed is left untouched so the player's edits are not lost.
     *
     * @throws IOException when the file cannot be read, written or parsed
     */
    public static ModConfig load(Path file) throws IOException {
        if (Files.notExists(file)) {
            ModConfig config = new ModConfig();
            Files.createDirectories(file.toAbsolutePath().getParent());
            Files.writeString(file, GSON.toJson(config));
            return config;
        }
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            ModConfig config = GSON.fromJson(reader, ModConfig.class);
            return config != null ? config.sanitize() : new ModConfig();
        } catch (JsonParseException ex) {
            throw new IOException("Invalid JSON in " + file, ex);
        }
    }
}
