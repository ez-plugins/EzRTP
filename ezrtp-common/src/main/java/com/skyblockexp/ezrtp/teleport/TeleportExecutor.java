package com.skyblockexp.ezrtp.teleport;

import com.skyblockexp.ezrtp.config.effects.ParticleSettings;
import com.skyblockexp.ezrtp.config.RandomTeleportSettings;
import com.skyblockexp.ezrtp.config.safety.SafetySettings;
import com.skyblockexp.ezrtp.message.MessageKey;
import com.skyblockexp.ezrtp.message.MessageProvider;
import com.skyblockexp.ezrtp.performance.PerformanceMonitor;
import com.skyblockexp.ezrtp.util.MessageUtil;
import com.skyblockexp.ezrtp.statistics.RtpStatistics;
import com.skyblockexp.ezrtp.teleport.queue.TeleportQueueManager;
import com.skyblockexp.ezrtp.teleport.SearchResult.SearchLimitType;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import com.skyblockexp.ezrtp.util.BlockCompat;
import com.skyblockexp.ezrtp.platform.PlatformScheduler;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Coordinates the teleportation process, handling countdowns, queueing, payment,
 * and final teleport execution.
 */
public final class TeleportExecutor {

    private final org.bukkit.plugin.java.JavaPlugin plugin;
    private final PlatformScheduler scheduler;
    private final TeleportPreCheckHandler preCheckHandler;
    private final TeleportResultHandler resultHandler;
    private final TeleportQueueManager queueManager;
    private final Supplier<RandomTeleportSettings> defaultSettingsSupplier;
    private final MessageProvider messageProvider;
    private final RtpStatistics statistics;
    private final TeleportCostCalculator costCalculator;
    private final CountdownManager countdownManager;
    private final TrailAnimator trails;
    private final LocationFinder locationFinder;
    private final Set<UUID> activeTeleportAttempts = ConcurrentHashMap.newKeySet();
    private volatile PerformanceMonitor performanceMonitor;
    private volatile DestinationPool destinationPool;

    public TeleportExecutor(org.bukkit.plugin.java.JavaPlugin plugin,
                            PlatformScheduler scheduler,
                            MessageProvider messageProvider,
                            RtpStatistics statistics,
                            TeleportCostCalculator costCalculator,
                            CountdownManager countdownManager,
                            LocationFinder locationFinder,
                            TeleportQueueManager queueManager,
                            Supplier<RandomTeleportSettings> defaultSettingsSupplier) {
        this.plugin = plugin;
        this.scheduler = scheduler;
        this.preCheckHandler = new TeleportPreCheckHandler(plugin, scheduler, messageProvider, costCalculator);
        this.resultHandler = new TeleportResultHandler(plugin, scheduler, messageProvider, statistics, locationFinder);
        this.queueManager = queueManager;
        this.defaultSettingsSupplier = defaultSettingsSupplier;
        this.messageProvider = messageProvider;
        this.statistics = statistics;
        this.costCalculator = costCalculator;
        this.countdownManager = countdownManager;
        this.trails = new TrailAnimator(scheduler);
        this.locationFinder = locationFinder;

        this.queueManager.setExecutionHandler(this::teleportQueuedPlayer);
    }

    public void setPerformanceMonitor(PerformanceMonitor performanceMonitor) {
        this.performanceMonitor = performanceMonitor;
    }

    public void teleportPlayer(Player player, TeleportReason reason) {
        teleportPlayer(player, defaultSettingsSupplier.get(), reason, null);
    }

    public void teleportPlayer(Player player, RandomTeleportSettings teleportSettings, TeleportReason reason) {
        teleportPlayer(player, teleportSettings, reason, null);
    }

    public void teleportPlayer(Player player, TeleportReason reason, Consumer<Boolean> callback) {
        teleportPlayer(player, defaultSettingsSupplier.get(), reason, callback);
    }

    public void teleportPlayer(Player player,
                               RandomTeleportSettings teleportSettings,
                               TeleportReason reason,
                               Consumer<Boolean> callback) {
        UUID playerId = player.getUniqueId();
        if (!activeTeleportAttempts.add(playerId)) {
            if (callback != null) callback.accept(false);
            return;
        }

        boolean handedOff = false;
        try {
            if (teleportSettings == null) {
                if (callback != null) callback.accept(false);
                return;
            }

            Consumer<Boolean> trackedCallback = withActiveAttemptCleanup(playerId, callback);

            // Critical memory check - prevent teleport if memory is critically low
            if (!preCheckHandler.checkMemorySafety(player, trackedCallback)) {
                return;
            }

            // Check payment before queuing
            if (!preCheckHandler.checkPayment(player, teleportSettings, reason)) {
                trackedCallback.accept(false);
                return;
            }

            if (queueManager.enqueueIfNeeded(player, teleportSettings, reason, callback)) {
                return;
            }

            handedOff = true;
            trails.startLoading(player, teleportSettings.getTrailAnimationSettings());
            countdownManager.startCountdown(player, teleportSettings, reason, trackedCallback,
                () -> performTeleport(player, teleportSettings, reason, trackedCallback, () -> clearActiveAttempt(playerId)));
        } finally {
            if (!handedOff) {
                clearActiveAttempt(playerId);
            }
        }
    }

    private void teleportQueuedPlayer(Player player,
                                      RandomTeleportSettings teleportSettings,
                                      TeleportReason reason,
                                      Consumer<Boolean> callback,
                                      Runnable completionHook) {
        UUID playerId = player.getUniqueId();
        if (!activeTeleportAttempts.add(playerId)) {
            if (callback != null) callback.accept(false);
            if (completionHook != null) {
                completionHook.run();
            }
            return;
        }

        Runnable trackedCompletionHook = () -> {
            try {
                if (completionHook != null) {
                    completionHook.run();
                }
            } finally {
                clearActiveAttempt(playerId);
            }
        };
        trails.startLoading(player, teleportSettings.getTrailAnimationSettings());
        performTeleport(player, teleportSettings, reason, callback, trackedCompletionHook);
    }

    private Consumer<Boolean> withActiveAttemptCleanup(UUID playerId, Consumer<Boolean> callback) {
        return success -> {
            try {
                if (callback != null) {
                    callback.accept(success);
                }
            } finally {
                clearActiveAttempt(playerId);
            }
        };
    }

    private void clearActiveAttempt(UUID playerId) {
        activeTeleportAttempts.remove(playerId);
        trails.stopLoading(playerId);
    }

    /** Uses a ready destination when the pool has one, otherwise searches now. */
    private CompletableFuture<SearchResult> findDestination(World world, RandomTeleportSettings settings) {
        DestinationPool pool = destinationPool;
        if (pool == null || !pool.serves(settings)) {
            return locationFinder.findSafeLocationAsync(world, settings);
        }
        return pool.take(world, settings).thenCompose(ready -> ready.isPresent()
                ? CompletableFuture.completedFuture(new SearchResult(ready, false, false))
                : locationFinder.findSafeLocationAsync(world, settings));
    }

    public void setDestinationPool(DestinationPool destinationPool) {
        this.destinationPool = destinationPool;
    }

    private void performTeleport(Player player,
                                 RandomTeleportSettings teleportSettings,
                                 TeleportReason reason,
                                 Consumer<Boolean> callback,
                                 Runnable completionHook) {
        final RandomTeleportSettings effectiveSettings = teleportSettings.isAutoWorld()
                ? teleportSettings.withWorldName(player.getWorld().getName())
                : teleportSettings;
        World world = plugin.getServer().getWorld(effectiveSettings.getWorldName());
        if (world == null) {
            if (!effectiveSettings.isSuppressPlayerMessages()) {
                com.skyblockexp.ezrtp.util.MessageUtil.send(player, messageProvider.format(MessageKey.WORLD_MISSING,
                    Map.of("world", effectiveSettings.getWorldName()), player));
            }
            if (callback != null) callback.accept(false);
            if (completionHook != null) completionHook.run();
            return;
        }

        if (!effectiveSettings.isSuppressPlayerMessages()) {
            if (reason == TeleportReason.JOIN) {
                com.skyblockexp.ezrtp.util.MessageUtil.send(player, messageProvider.format(MessageKey.JOIN_SEARCHING, player));
            } else {
                com.skyblockexp.ezrtp.util.MessageUtil.send(player, messageProvider.format(MessageKey.TELEPORTING, player));
            }
        }

        long startTime = System.currentTimeMillis();
        CompletableFuture<SearchResult> locationSearchFuture = findDestination(world, effectiveSettings);
        boolean rareSearch = locationFinder.isRareSearch(effectiveSettings);
        long searchTimeoutMillis = resolveSearchTimeoutMillis(effectiveSettings, rareSearch);
        CompletableFuture<SearchResult> completionFuture = locationSearchFuture;
        if (searchTimeoutMillis > 0) {
            completionFuture = locationSearchFuture.orTimeout(searchTimeoutMillis, TimeUnit.MILLISECONDS);
        }

        completionFuture.whenComplete((result, throwable) -> {
            Runnable task = () -> {
                long duration = System.currentTimeMillis() - startTime;
                boolean success = false;
                org.bukkit.block.Biome biome = null;
                boolean cacheHit = result != null && result.cacheHit();
                boolean cacheChecked = result != null && result.cacheChecked();
                Location validLocation = null;
                boolean asyncTeleportStarted = false;

                try {
                    if (throwable != null || result == null || result.location().isEmpty()) {
                        if (throwable != null && effectiveSettings.isDebugRejectionLoggingEnabled()) {
                            plugin.getLogger().warning("EzRTP debug: location search failed for player '"
                                    + player.getName() + "' in world '" + world.getName() + "' after "
                                    + duration + "ms: " + throwable.getClass().getSimpleName() + " - "
                                    + throwable.getMessage());
                        }
                        resultHandler.handleFailure(player, effectiveSettings, result, duration, biome, cacheHit, cacheChecked);
                        if (callback != null) callback.accept(false);
                        return;
                    }

                    validLocation = result.location().get();

                    if (!player.isOnline()) {
                        locationFinder.cacheValidLocation(validLocation, effectiveSettings);
                        statistics.recordPlayerOfflineOrCancelledFailure();
                        statistics.recordAttempt(false, duration, biome, cacheHit, cacheChecked);
                        if (callback != null) callback.accept(false);
                        return;
                    }

                    double resolvedCost = costCalculator.calculateCost(player, teleportSettings);
                    if (costCalculator.requiresPayment(reason, resolvedCost)
                            && !costCalculator.withdraw(player, resolvedCost)) {
                        locationFinder.cacheValidLocation(validLocation, teleportSettings);
                        if (!effectiveSettings.isSuppressPlayerMessages()) {
                            com.skyblockexp.ezrtp.util.MessageUtil.send(player, messageProvider.format(MessageKey.INSUFFICIENT_FUNDS,
                                Map.of("cost", String.format(java.util.Locale.US, "%.2f", resolvedCost)), player));
                        }
                        statistics.recordEconomyFailure();
                        statistics.recordAttempt(false, duration, biome, cacheHit, cacheChecked);
                        if (callback != null) callback.accept(false);
                        return;
                    }

                    Location destination = TeleportDestinationAdjuster.adjustForSafety(validLocation, effectiveSettings);
                    final org.bukkit.block.Biome finalBiome = destination.getBlock().getBiome();
                    biome = finalBiome;

                    // Capture effectively-final locals for the async completion handler.
                    final Location finalDestination = destination;
                    final long finalDuration = duration;
                    final boolean finalCacheHit = cacheHit;
                    final boolean finalCacheChecked = cacheChecked;
                    final Location finalValidLocation = validLocation;

                    asyncTeleportStarted = true;
                    scheduler.teleportAsync(player, destination).whenComplete((tpSuccess, tpErr) -> {
                        boolean tpResult = Boolean.TRUE.equals(tpSuccess) && tpErr == null;
                        if (tpResult) {
                            resultHandler.handleSuccess(player, finalDestination, result, effectiveSettings,
                                    finalDuration, finalBiome, finalCacheHit, finalCacheChecked, finalValidLocation);
                            trails.stopLoading(player.getUniqueId());
                            trails.playLanding(player, finalDestination, effectiveSettings.getTrailAnimationSettings());
                        } else {
                            locationFinder.cacheValidLocation(finalValidLocation, effectiveSettings);
                            if (!effectiveSettings.isSuppressPlayerMessages()) {
                                com.skyblockexp.ezrtp.util.MessageUtil.send(player,
                                        messageProvider.format(MessageKey.TELEPORT_FAILED, player));
                            }
                            statistics.recordTeleportApiFailure();
                            statistics.recordAttempt(false, finalDuration, finalBiome, finalCacheHit, finalCacheChecked);
                        }
                        if (callback != null) callback.accept(tpResult);
                        if (completionHook != null) completionHook.run();
                        PerformanceMonitor pm = performanceMonitor;
                        if (pm != null) pm.afterOperation(finalDuration, world.getName());
                    });

                } finally {
                    // Only run cleanup for pre-teleport failures. When asyncTeleportStarted
                    // is true the whenComplete handler above is responsible for invoking
                    // the callback, completionHook, and performance monitor.
                    if (!asyncTeleportStarted) {
                        if (callback != null) callback.accept(success);
                        if (completionHook != null) completionHook.run();
                        PerformanceMonitor pm = performanceMonitor;
                        if (pm != null) pm.afterOperation(duration, world.getName());
                    }
                }
            };

            try {
                if (result != null && result.location().isPresent()) {
                    Location dest = result.location().get();
                    World destWorld = dest.getWorld();
                    if (destWorld != null) {
                        scheduler.executeRegion(
                                destWorld, dest.getBlockX() >> 4, dest.getBlockZ() >> 4, task);
                    } else {
                        scheduler.executeGlobal(task);
                    }
                } else {
                    scheduler.executeGlobal(task);
                }
            } catch (IllegalStateException ex) {
                if (callback != null) callback.accept(false);
                if (completionHook != null) completionHook.run();
            }
        });
    }

    long resolveSearchTimeoutMillis(RandomTeleportSettings settings, boolean rareSearch) {
        if (settings == null || settings.getBiomeSearchSettings() == null) {
            return 30_000L;
        }

        int selectedLimit = rareSearch
            ? settings.getBiomeSearchSettings().getMaxWallClockMillisRare()
            : settings.getBiomeSearchSettings().getMaxWallClockMillis();
        if (selectedLimit <= 0) {
            return 0L;
        }

        // Small grace period for scheduler hand-off and chunk queue processing.
        return Math.max(5_000L, selectedLimit + 5_000L);
    }

    private void handleTeleportFailure(Player player,
                                       RandomTeleportSettings teleportSettings,
                                       SearchResult result,
                                       long duration,
                                       org.bukkit.block.Biome biome,
                                       boolean cacheHit,
                                       boolean cacheChecked,
                                       Consumer<Boolean> callback) {
        resultHandler.handleFailure(player, teleportSettings, result, duration, biome, cacheHit, cacheChecked);
        if (callback != null) callback.accept(false);
    }

    public void shutdown() {
        countdownManager.shutdown();
        trails.shutdown();
        queueManager.shutdown();
    }

    com.skyblockexp.ezrtp.teleport.heatmap.HeatmapSimulationStore getTeleportHistory() {
        return resultHandler.getTeleportHistory();
    }
}
