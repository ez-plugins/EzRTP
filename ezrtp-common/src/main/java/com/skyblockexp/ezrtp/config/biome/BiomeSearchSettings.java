package com.skyblockexp.ezrtp.config.biome;

import org.bukkit.configuration.ConfigurationSection;

/**
 * Configuration container for biome-constrained search safeguards.
 */
public final class BiomeSearchSettings {

    public enum FailoverMode {
        CACHE,
        GENERIC,
        ABORT;

        public static FailoverMode fromString(String value, FailoverMode fallback) {
            if (value == null) {
                return fallback;
            }
            String normalized = value.trim().toUpperCase().replace('-', '_');
            // Accept "cached-location" / "cached_location" as an alias for CACHE
            if ("CACHED_LOCATION".equals(normalized)) {
                return CACHE;
            }
            try {
                return FailoverMode.valueOf(normalized);
            } catch (IllegalArgumentException ex) {
                return fallback;
            }
        }
    }

    private final int maxWallClockMillis;
    private final int maxWallClockMillisRare;
    private final int maxBiomeRejections;
    private final int maxBiomeRejectionsRare;
    private final int maxChunkLoads;
    private final int maxChunkLoadsRare;
    private final int minBiomeAttempts;
    private final FailoverMode failoverMode;
    private final boolean asyncMode;

    public BiomeSearchSettings(int maxWallClockMillis,
                               int maxWallClockMillisRare,
                               int maxBiomeRejections,
                               int maxBiomeRejectionsRare,
                               int maxChunkLoads,
                               int maxChunkLoadsRare,
                               int minBiomeAttempts,
                               FailoverMode failoverMode) {
        this(maxWallClockMillis, maxWallClockMillisRare, maxBiomeRejections, maxBiomeRejectionsRare,
            maxChunkLoads, maxChunkLoadsRare, minBiomeAttempts, failoverMode, true);
    }

    public BiomeSearchSettings(int maxWallClockMillis,
                               int maxWallClockMillisRare,
                               int maxBiomeRejections,
                               int maxBiomeRejectionsRare,
                               int maxChunkLoads,
                               int maxChunkLoadsRare,
                               int minBiomeAttempts,
                               FailoverMode failoverMode,
                               boolean asyncMode) {
        this.maxWallClockMillis = Math.max(0, maxWallClockMillis);
        this.maxWallClockMillisRare = Math.max(0, maxWallClockMillisRare);
        this.maxBiomeRejections = Math.max(0, maxBiomeRejections);
        this.maxBiomeRejectionsRare = Math.max(0, maxBiomeRejectionsRare);
        this.maxChunkLoads = Math.max(0, maxChunkLoads);
        this.maxChunkLoadsRare = Math.max(0, maxChunkLoadsRare);
        this.minBiomeAttempts = Math.max(1, minBiomeAttempts);
        this.failoverMode = failoverMode != null ? failoverMode : FailoverMode.CACHE;
        this.asyncMode = asyncMode;
    }

    public int getMaxWallClockMillis() {
        return maxWallClockMillis;
    }

    public int getMaxWallClockMillisRare() {
        return maxWallClockMillisRare;
    }

    public int getMaxBiomeRejections() {
        return maxBiomeRejections;
    }

    public int getMaxBiomeRejectionsRare() {
        return maxBiomeRejectionsRare;
    }

    public int getMaxChunkLoads() {
        return maxChunkLoads;
    }

    public int getMaxChunkLoadsRare() {
        return maxChunkLoadsRare;
    }

    public int getMinBiomeAttempts() {
        return minBiomeAttempts;
    }

    public FailoverMode getFailoverMode() {
        return failoverMode;
    }

    /**
     * When {@code false}, the biome search is serialised through a single dedicated thread
     * (bounded concurrency) instead of the common fork-join pool. Defaults to {@code true}.
     */
    public boolean isAsyncMode() {
        return asyncMode;
    }

    private static final int DEFAULT_MAX_WALL_CLOCK_MILLIS = 60_000;
    private static final int DEFAULT_MAX_WALL_CLOCK_MILLIS_RARE = 8_000;
    private static final int DEFAULT_MAX_CHUNK_LOADS = 32;
    private static final int DEFAULT_MAX_CHUNK_LOADS_RARE = 16;

    /** Limits applied to every search, with or without biome filters. */
    public static BiomeSearchSettings defaults() {
        return new BiomeSearchSettings(DEFAULT_MAX_WALL_CLOCK_MILLIS, DEFAULT_MAX_WALL_CLOCK_MILLIS_RARE, 0, 64,
            DEFAULT_MAX_CHUNK_LOADS, DEFAULT_MAX_CHUNK_LOADS_RARE, 96, FailoverMode.CACHE, true);
    }

    public static BiomeSearchSettings fromConfiguration(ConfigurationSection section, BiomeSearchSettings fallback) {
        if (section == null) {
            return fallback != null ? fallback : defaults();
        }
        BiomeSearchSettings base = fallback != null ? fallback : defaults();
        int maxWallClock = resolveWallClock(section, "max-wait-seconds", "max-total-time-ms", "max-wall-clock-millis",
            base.getMaxWallClockMillis(), DEFAULT_MAX_WALL_CLOCK_MILLIS);
        int maxWallClockRare = resolveWallClock(section, "max-wait-seconds-rare", "max-total-time-ms-rare", "max-wall-clock-millis-rare",
            base.getMaxWallClockMillisRare(), DEFAULT_MAX_WALL_CLOCK_MILLIS_RARE);
        int maxBiomeRejections = Math.max(0, section.getInt("max-biome-rejections", base.getMaxBiomeRejections()));
        int maxBiomeRejectionsRare = Math.max(0, section.getInt("max-biome-rejections-rare", base.getMaxBiomeRejectionsRare()));
        int maxChunkLoads = section.isSet("max-chunk-loads")
            ? resolveLimit(section.getInt("max-chunk-loads"), DEFAULT_MAX_CHUNK_LOADS)
            : base.getMaxChunkLoads();
        int maxChunkLoadsRare = section.isSet("max-chunk-loads-rare")
            ? resolveLimit(section.getInt("max-chunk-loads-rare"), DEFAULT_MAX_CHUNK_LOADS_RARE)
            : base.getMaxChunkLoadsRare();
        int minBiomeAttempts = Math.max(1, section.getInt("min-biome-attempts", base.getMinBiomeAttempts()));
        // "fallback-on-timeout" takes precedence over the legacy "failover-mode" key
        String failoverRaw = section.isSet("fallback-on-timeout")
            ? section.getString("fallback-on-timeout")
            : section.getString("failover-mode");
        FailoverMode failoverMode = FailoverMode.fromString(failoverRaw, base.getFailoverMode());
        boolean asyncMode = section.getBoolean("async-mode", base.isAsyncMode());
        return new BiomeSearchSettings(maxWallClock, maxWallClockRare, maxBiomeRejections, maxBiomeRejectionsRare,
            maxChunkLoads, maxChunkLoadsRare, minBiomeAttempts, failoverMode, asyncMode);
    }

    /**
     * Maps a configured limit to its internal value: {@code 0} selects the safe default and a
     * negative value removes the limit (stored as {@code 0}).
     */
    private static int resolveLimit(int configured, int safeDefault) {
        if (configured == 0) {
            return safeDefault;
        }
        return Math.max(0, configured);
    }

    private static int resolveWallClock(ConfigurationSection section,
                                        String secondsKey,
                                        String millisKey,
                                        String legacyMillisKey,
                                        int fallbackMillis,
                                        int safeDefault) {
        // Priority: seconds key (legacy) > new millis key > legacy millis alias > fallback
        if (section.isSet(secondsKey)) {
            return resolveLimit(section.getInt(secondsKey), safeDefault / 1000) * 1000;
        }
        if (section.isSet(millisKey)) {
            return resolveLimit(section.getInt(millisKey), safeDefault);
        }
        if (section.isSet(legacyMillisKey)) {
            return resolveLimit(section.getInt(legacyMillisKey), safeDefault);
        }
        return Math.max(0, fallbackMillis);
    }
}