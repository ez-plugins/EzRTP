package com.skyblockexp.ezrtp.config.teleport;

import org.bukkit.configuration.ConfigurationSection;

/**
 * Global chunk loading configuration. On Paper 1.21+, the async chunk API removes the need
 * for tick-based throttling; use {@code use-paper-async-api: auto-detect} (the default) to
 * bypass the throttle queue automatically on qualifying servers.
 *
 * <p>The legacy flat format ({@code enabled/interval-ticks/max-chunks-per-tick} at the top
 * level) is still accepted and silently migrated: it maps to {@link PaperAsyncApiMode#AUTO_DETECT}
 * with the legacy throttle settings preserved.
 */
public final class ChunkLoadingSettings {

    /** Controls whether the Paper async chunk API is used to bypass the throttle queue. */
    public enum PaperAsyncApiMode {
        /** Use the async API when Paper 1.21+ is detected at runtime (default). */
        AUTO_DETECT,
        /** Always use the async passthrough, regardless of platform. */
        ALWAYS,
        /** Never use the async passthrough; always apply the legacy throttle. */
        NEVER;

        /** Parses {@code auto-detect}, {@code true}/{@code always}, {@code false}/{@code never}. */
        public static PaperAsyncApiMode fromString(String value, PaperAsyncApiMode defaultMode) {
            if (value == null) return defaultMode;
            return switch (value.toLowerCase(java.util.Locale.ROOT).trim()) {
                case "auto-detect", "auto" -> AUTO_DETECT;
                case "always", "true" -> ALWAYS;
                case "never", "false" -> NEVER;
                default -> defaultMode;
            };
        }
    }

    /** Throttle settings used on platforms that do not support the Paper async API. */
    public static final class LegacyThrottleSettings {

        private final boolean enabled;
        private final long processingIntervalTicks;
        private final int maxChunksPerTick;

        public LegacyThrottleSettings(boolean enabled, long processingIntervalTicks, int maxChunksPerTick) {
            this.enabled = enabled;
            this.processingIntervalTicks = Math.max(1L, processingIntervalTicks);
            this.maxChunksPerTick = Math.max(1, maxChunksPerTick);
        }

        public boolean isEnabled() {
            return enabled;
        }

        public long getProcessingIntervalTicks() {
            return processingIntervalTicks;
        }

        public int getMaxChunksPerTick() {
            return maxChunksPerTick;
        }

        public static LegacyThrottleSettings defaults() {
            return new LegacyThrottleSettings(true, 3L, 2);
        }

        static LegacyThrottleSettings fromSection(ConfigurationSection section, LegacyThrottleSettings fallback) {
            LegacyThrottleSettings def = fallback != null ? fallback : defaults();
            if (section == null) return def;
            boolean enabled = section.getBoolean("enabled", def.isEnabled());
            long interval = section.getLong("interval-ticks", def.getProcessingIntervalTicks());
            int maxChunks = section.getInt("max-chunks-per-tick", def.getMaxChunksPerTick());
            return new LegacyThrottleSettings(enabled, interval, maxChunks);
        }
    }

    /**
     * Destinations searched ahead of time so a teleport does not have to wait for a search.
     * Opt-in, because kept chunks use memory.
     */
    public record DestinationPoolSettings(boolean enabled,
                                          int size,
                                          long refillIntervalTicks,
                                          int maxAgeSeconds,
                                          boolean keepChunksLoaded,
                                          int minFreeMemoryMb,
                                          AutoSize autoSize) {

        /** Pool size that grows with the number of online players, up to {@code max}. */
        public record AutoSize(int min, int playersPerExtra, int max) {

            public AutoSize {
                min = Math.max(1, Math.min(64, min));
                playersPerExtra = Math.max(1, playersPerExtra);
                max = Math.max(min, Math.min(64, max));
            }

            static AutoSize fromSection(ConfigurationSection section, AutoSize fallback) {
                AutoSize def = fallback != null ? fallback : new AutoSize(5, 2, 20);
                if (section == null) return def;
                return new AutoSize(
                        section.getInt("min", def.min()),
                        section.getInt("players-per-extra", def.playersPerExtra()),
                        section.getInt("max", def.max()));
            }
        }

        public DestinationPoolSettings {
            size = Math.max(1, Math.min(64, size));
            refillIntervalTicks = Math.max(1L, refillIntervalTicks);
            maxAgeSeconds = Math.max(1, maxAgeSeconds);
            minFreeMemoryMb = Math.max(0, minFreeMemoryMb);
        }

        public static DestinationPoolSettings disabled() {
            return new DestinationPoolSettings(false, 5, 20L, 600, true, 512, null);
        }

        /** Number of destinations to keep ready per pool for this many online players. */
        public int targetSize(int onlinePlayers) {
            if (autoSize == null) return size;
            return Math.min(autoSize.max(), autoSize.min() + onlinePlayers / autoSize.playersPerExtra());
        }

        static DestinationPoolSettings fromSection(ConfigurationSection section,
                                                   DestinationPoolSettings fallback) {
            DestinationPoolSettings def = fallback != null ? fallback : disabled();
            if (section == null) return def;
            // "size" is either a number or "auto". Without the key, the fallback's choice stands.
            boolean auto = section.contains("size")
                    ? "auto".equalsIgnoreCase(String.valueOf(section.get("size")).trim())
                    : def.autoSize() != null;
            return new DestinationPoolSettings(
                    section.getBoolean("enabled", def.enabled()),
                    section.getInt("size", def.size()),
                    section.getLong("refill-interval-ticks", def.refillIntervalTicks()),
                    section.getInt("max-age-seconds", def.maxAgeSeconds()),
                    section.getBoolean("keep-chunks-loaded", def.keepChunksLoaded()),
                    section.getInt("min-free-memory-mb", def.minFreeMemoryMb()),
                    auto ? AutoSize.fromSection(section.getConfigurationSection("auto"), def.autoSize()) : null);
        }
    }

    private final PaperAsyncApiMode usePaperAsyncApi;
    private final LegacyThrottleSettings legacyThrottle;
    private final boolean onlyGeneratedChunks;
    private final DestinationPoolSettings destinationPool;

    public ChunkLoadingSettings(PaperAsyncApiMode usePaperAsyncApi, LegacyThrottleSettings legacyThrottle) {
        this(usePaperAsyncApi, legacyThrottle, false);
    }

    public ChunkLoadingSettings(PaperAsyncApiMode usePaperAsyncApi, LegacyThrottleSettings legacyThrottle,
                                boolean onlyGeneratedChunks) {
        this(usePaperAsyncApi, legacyThrottle, onlyGeneratedChunks, DestinationPoolSettings.disabled());
    }

    public ChunkLoadingSettings(PaperAsyncApiMode usePaperAsyncApi, LegacyThrottleSettings legacyThrottle,
                                boolean onlyGeneratedChunks, DestinationPoolSettings destinationPool) {
        this.destinationPool = destinationPool != null ? destinationPool : DestinationPoolSettings.disabled();
        this.onlyGeneratedChunks = onlyGeneratedChunks;
        this.usePaperAsyncApi = usePaperAsyncApi != null ? usePaperAsyncApi : PaperAsyncApiMode.AUTO_DETECT;
        this.legacyThrottle = legacyThrottle != null ? legacyThrottle : LegacyThrottleSettings.defaults();
    }

    // ── Legacy convenience constructor (used by RareBiomeOptimizationSettings and similar) ──

    /**
     * Creates a settings object with {@link PaperAsyncApiMode#AUTO_DETECT} and the supplied
     * legacy throttle values. Maintained for callers that still use the old three-arg form.
     */
    public ChunkLoadingSettings(boolean enabled, long processingIntervalTicks, int maxChunksPerTick) {
        this(PaperAsyncApiMode.AUTO_DETECT, new LegacyThrottleSettings(enabled, processingIntervalTicks, maxChunksPerTick));
    }

    /** Whether searches skip chunks that have never been generated. */
    public boolean isOnlyGeneratedChunks() {
        return onlyGeneratedChunks;
    }

    public DestinationPoolSettings getDestinationPool() {
        return destinationPool;
    }

    public PaperAsyncApiMode getUsePaperAsyncApi() {
        return usePaperAsyncApi;
    }

    public LegacyThrottleSettings getLegacyThrottle() {
        return legacyThrottle;
    }

    // ── Legacy accessors kept for backward-compatible call sites ──

    /** @deprecated Use {@link #getLegacyThrottle()}{@code .isEnabled()} */
    @Deprecated
    public boolean isEnabled() {
        return legacyThrottle.isEnabled();
    }

    /** @deprecated Use {@link #getLegacyThrottle()}{@code .getProcessingIntervalTicks()} */
    @Deprecated
    public long getProcessingIntervalTicks() {
        return legacyThrottle.getProcessingIntervalTicks();
    }

    /** @deprecated Use {@link #getLegacyThrottle()}{@code .getMaxChunksPerTick()} */
    @Deprecated
    public int getMaxChunksPerTick() {
        return legacyThrottle.getMaxChunksPerTick();
    }

    public static ChunkLoadingSettings defaults() {
        return new ChunkLoadingSettings(PaperAsyncApiMode.AUTO_DETECT, LegacyThrottleSettings.defaults());
    }

    public static ChunkLoadingSettings fromConfiguration(ConfigurationSection section, ChunkLoadingSettings fallback) {
        ChunkLoadingSettings def = fallback != null ? fallback : defaults();
        if (section == null) {
            return def;
        }

        boolean onlyGenerated = section.getBoolean("only-generated-chunks", def.isOnlyGeneratedChunks());
        DestinationPoolSettings pool = DestinationPoolSettings.fromSection(
                section.getConfigurationSection("destination-pool"), def.getDestinationPool());

        // New format: has use-paper-async-api or legacy-throttle sub-section.
        // Old (legacy) flat format: has enabled/interval-ticks/max-chunks-per-tick at the top level.
        boolean hasNewKey = section.contains("use-paper-async-api") || section.isConfigurationSection("legacy-throttle");
        if (hasNewKey) {
            String modeStr = section.getString("use-paper-async-api", null);
            PaperAsyncApiMode mode = PaperAsyncApiMode.fromString(modeStr, def.getUsePaperAsyncApi());
            ConfigurationSection legacySection = section.getConfigurationSection("legacy-throttle");
            LegacyThrottleSettings legacy = LegacyThrottleSettings.fromSection(legacySection, def.getLegacyThrottle());
            return new ChunkLoadingSettings(mode, legacy, onlyGenerated, pool);
        }

        // Legacy flat format — silently migrate.
        boolean enabled = section.getBoolean("enabled", def.getLegacyThrottle().isEnabled());
        long interval = section.getLong("interval-ticks", def.getLegacyThrottle().getProcessingIntervalTicks());
        int maxChunks = section.getInt("max-chunks-per-tick", def.getLegacyThrottle().getMaxChunksPerTick());
        return new ChunkLoadingSettings(
                PaperAsyncApiMode.AUTO_DETECT,
                new LegacyThrottleSettings(enabled, interval, maxChunks),
                onlyGenerated,
                pool);
    }
}
