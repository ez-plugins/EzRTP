package com.skyblockexp.ezrtp.teleport.queue;

import com.skyblockexp.ezrtp.platform.ChunkLoadStrategy;
import com.skyblockexp.ezrtp.platform.PlatformScheduler;
import com.skyblockexp.ezrtp.platform.PlatformTask;
import com.skyblockexp.ezrtp.statistics.RtpStatistics;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Manages a queue of chunk loading operations to spread the load across multiple ticks.
 * This helps reduce server strain from RTP-related chunk loading by processing
 * a limited number of chunk loads per tick.
 */
public final class ChunkLoadQueue {

    private static final long DEFAULT_PROCESSING_INTERVAL_TICKS = 1L; // Process every tick
    private static final int DEFAULT_MAX_CHUNKS_PER_TICK = 1; // Maximum chunks to load per tick
    private static final long NANOS_PER_TICK = 50_000_000L;
    private static final long MAX_BLOCKING_BACKOFF_NANOS = 5_000_000_000L;

    private final JavaPlugin plugin;
    private final ChunkLoadStrategy chunkLoadStrategy;
    private final PlatformScheduler scheduler;
    private final Queue<ChunkLoadRequest> queue = new ConcurrentLinkedQueue<>();
    private final AtomicBoolean processing = new AtomicBoolean(false);
    private PlatformTask processingTask;
    private final AtomicBoolean processingTaskCancelled = new AtomicBoolean(false);
    private volatile long processingIntervalTicks = DEFAULT_PROCESSING_INTERVAL_TICKS;
    private volatile int maxChunksPerTick = DEFAULT_MAX_CHUNKS_PER_TICK;
    private volatile boolean enabled;
    /**
     * When {@code true}, {@link #requestChunkLoad} bypasses the tick-based queue entirely and
     * delegates straight to the underlying {@link ChunkLoadStrategy}. Used on Paper 1.21+ where
     * {@code World.getChunkAtAsync()} is genuinely non-blocking, making the throttle
     * counterproductive.
     */
    private volatile boolean asyncPassthrough = false;
    private final AtomicBoolean schedulerFallbackLogged = new AtomicBoolean(false);
    private volatile long minFreeMemoryMb = 256L; // Default 256MB minimum free memory
    private volatile RtpStatistics statistics;
    /** {@link System#nanoTime()} before which no further blocking load is started. */
    private volatile long nextBlockingLoadNanos = System.nanoTime();

    public ChunkLoadQueue(JavaPlugin plugin, ChunkLoadStrategy chunkLoadStrategy, PlatformScheduler scheduler) {
        this.plugin = plugin;
        this.chunkLoadStrategy = chunkLoadStrategy;
        this.scheduler = scheduler;
        this.enabled = true;
    }

    /**
     * Enables or disables the chunk load queue.
     */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        if (!enabled) {
            stop();
            queue.clear();
        } else if (processing.get()) {
            // Restart processing if it was running
            startProcessing();
        }
    }

    public void setStatistics(RtpStatistics statistics) {
        this.statistics = statistics;
    }

    /**
     * Updates throughput controls for the queue.
     */
    public void configure(long intervalTicks, int maxChunksPerTick) {
        this.processingIntervalTicks = Math.max(1L, intervalTicks);
        this.maxChunksPerTick = Math.max(1, maxChunksPerTick);
        if (processing.get()) {
            startProcessing();
        }
    }

    /**
     * Configures memory-aware chunk loading limits.
     * Reduces chunk loading rate when memory is low to prevent OOM.
     */
    public void configureMemorySafety(long minFreeMemoryMb) {
        // Store the minimum free memory threshold for memory checks
        this.minFreeMemoryMb = minFreeMemoryMb;
    }

    /**
     * Returns whether the queue is currently enabled.
     */
    public boolean isEnabled() {
        return enabled;
    }

    /**
     * Enables or disables async-passthrough mode.
     *
     * <p>When {@code true}, {@link #requestChunkLoad} skips the tick-based throttle queue and
     * calls the underlying strategy immediately inside a region-safe callback. The scheduler
     * task is stopped because it is no longer needed.
     *
     * <p>When {@code false}, normal throttled queuing resumes on the next
     * {@link #requestChunkLoad} call.
     *
     * @param passthrough {@code true} to enable the Paper async fast-path
     */
    public void setAsyncPassthrough(boolean passthrough) {
        this.asyncPassthrough = passthrough;
        if (passthrough) {
            // No tick task needed for passthrough — cancel any running one.
            stop();
        }
    }

    /**
     * Returns whether async-passthrough mode is active.
     */
    public boolean isAsyncPassthrough() {
        return asyncPassthrough;
    }

    /**
     * Requests a chunk to be loaded asynchronously through the queue.
     * Returns a CompletableFuture that completes when the chunk is loaded.
     *
     * @param world The world containing the chunk
     * @param chunkX Chunk X coordinate
     * @param chunkZ Chunk Z coordinate
     * @return Future that completes with the loaded chunk
     */
    public CompletableFuture<Chunk> requestChunkLoad(World world, int chunkX, int chunkZ) {
        return request(world, chunkX, chunkZ, false);
    }

    /**
     * Like {@link #requestChunkLoad}, but never generates terrain: completes with {@code null}
     * when the chunk is not fully generated.
     */
    public CompletableFuture<Chunk> requestExistingChunkLoad(World world, int chunkX, int chunkZ) {
        return request(world, chunkX, chunkZ, true);
    }

    private CompletableFuture<Chunk> load(World world, int chunkX, int chunkZ, boolean existingOnly) {
        // Spigot reports half-generated chunks as generated, and a plain load finishes generating
        // them. loadChunk(x, z, false) refuses them instead. Asynchronous (Paper) loaders do not
        // need this: Paper only reports fully generated chunks.
        if (existingOnly && !chunkLoadStrategy.isAsynchronous()) {
            return CompletableFuture.completedFuture(
                    world.loadChunk(chunkX, chunkZ, false) ? world.getChunkAt(chunkX, chunkZ) : null);
        }
        return chunkLoadStrategy.loadChunk(world, chunkX, chunkZ);
    }

    private CompletableFuture<Chunk> request(World world, int chunkX, int chunkZ, boolean existingOnly) {
        // Async-passthrough fast-path: bypass the throttle queue entirely.
        // Used on Paper 1.21+ where getChunkAtAsync() is genuinely non-blocking.
        if (asyncPassthrough) {
            CompletableFuture<Chunk> future = new CompletableFuture<>();
            scheduler.executeRegion(world, chunkX, chunkZ, () -> {
                try {
                    if (world.isChunkLoaded(chunkX, chunkZ)) {
                        future.complete(world.getChunkAt(chunkX, chunkZ));
                        return;
                    }
                    CompletableFuture<Chunk> loadFuture = load(world, chunkX, chunkZ, existingOnly);
                    boolean isAsync = !loadFuture.isDone();
                    loadFuture.whenComplete((chunk, ex) -> {
                        RtpStatistics stats = statistics;
                        if (stats != null) {
                            stats.recordChunkLoad(isAsync);
                        }
                        if (ex != null) {
                            future.completeExceptionally(ex);
                        } else {
                            future.complete(chunk);
                        }
                    });
                } catch (Exception e) {
                    future.completeExceptionally(e);
                }
            });
            return future;
        }

        if (!enabled) {
            // If disabled, load immediately without queueing
            CompletableFuture<Chunk> future = new CompletableFuture<>();
            scheduler.executeRegion(world, chunkX, chunkZ, () -> {
                if (existingOnly) {
                    load(world, chunkX, chunkZ, true).whenComplete((chunk, ex) -> {
                        if (ex != null) {
                            future.completeExceptionally(ex);
                        } else {
                            future.complete(chunk);
                        }
                    });
                    return;
                }
                world.loadChunk(chunkX, chunkZ);
                future.complete(world.getChunkAt(chunkX, chunkZ));
            });
            return future;
        }

        CompletableFuture<Chunk> future = new CompletableFuture<>();
        ChunkLoadRequest request = new ChunkLoadRequest(world, chunkX, chunkZ, existingOnly, future);
        queue.offer(request);

        // Start processing if not already running
        if (!processing.getAndSet(true)) {
            startProcessing();
        }

        return future;
    }

    /**
     * Returns the current queue size.
     */
    public int getQueueSize() {
        return queue.size();
    }

    /**
     * Starts processing the chunk load queue.
     */
    private void startProcessing() {
        synchronized (this) {
            // If a running task exists and is not marked cancelled, leave it running
            if (processingTask != null && !processingTaskCancelled.get()) {
                return;
            }

            // Cancel any existing scheduled task (best-effort) and mark it cancelled locally
            if (processingTask != null) {
                processingTaskCancelled.set(true);
                try {
                    processingTask.cancel();
                } catch (Exception ignored) {
                    // ignore
                }
                processingTask = null;
            }

            // Reset cancelled flag for the new task
            processingTaskCancelled.set(false);
            try {
                processingTask = scheduler.scheduleRepeating(this::processQueue,
                        processingIntervalTicks,
                        processingIntervalTicks);
            } catch (Exception ex) {
                activateSynchronousFallback("scheduler threw while scheduling repeating task: " + ex.getMessage());
                return;
            }

            if (processingTask == null) {
                activateSynchronousFallback("scheduler returned null for repeating task");
            }
        }
    }

    /**
     * Processes queued chunk loads.
     */
    private void processQueue() {
        // Bail out early if stop() requested or task was cancelled externally
        if (processingTaskCancelled.get()) {
            processing.set(false);
            stop();
            return;
        }

        if (!enabled || queue.isEmpty()) {
            if (queue.isEmpty()) {
                processing.set(false);
                stop();
            }
            return;
        }

        // Ticks alone do not space out blocking loads: after a stall the server runs the missed
        // ticks back to back, so also wait in real time.
        if (System.nanoTime() - nextBlockingLoadNanos < 0) {
            return;
        }

        // Check memory and adjust processing rate
        int effectiveMaxChunks = maxChunksPerTick;
        if (minFreeMemoryMb > 0) {
            Runtime runtime = Runtime.getRuntime();
            long freeMemoryMb = (runtime.freeMemory() + (runtime.maxMemory() - runtime.totalMemory())) / (1024L * 1024L);
            if (freeMemoryMb < minFreeMemoryMb) {
                // Reduce chunk loading rate when memory is low (minimum 1 chunk per tick)
                effectiveMaxChunks = Math.max(1, maxChunksPerTick / 2);
            }
        }

        int processed = 0;
        while (processed < effectiveMaxChunks && !queue.isEmpty()) {
            ChunkLoadRequest request = queue.poll();
            if (request != null) {
                processChunkLoad(request);
                processed++;
            }
        }
    }

    /**
     * Processes a single chunk load request.
     */
    private void processChunkLoad(ChunkLoadRequest request) {
        try {
            World world = request.world();
            int chunkX = request.chunkX();
            int chunkZ = request.chunkZ();

            scheduler.executeRegion(world, chunkX, chunkZ, () -> {
                try {
                    // Check if chunk is already loaded
                    if (world.isChunkLoaded(chunkX, chunkZ)) {
                        request.future().complete(world.getChunkAt(chunkX, chunkZ));
                        return;
                    }
                    long loadStarted = System.nanoTime();
                    java.util.concurrent.CompletableFuture<Chunk> loadFuture =
                            load(world, chunkX, chunkZ, request.existingOnly());
                    boolean isAsync = !loadFuture.isDone();
                    if (!isAsync) {
                        backOffAfterBlockingLoad(loadStarted);
                    }
                    loadFuture.whenComplete((chunk, ex) -> {
                        RtpStatistics stats = statistics;
                        if (stats != null) {
                            stats.recordChunkLoad(isAsync);
                        }
                        if (ex != null) {
                            request.future().completeExceptionally(ex);
                            return;
                        }
                        request.future().complete(chunk);
                    });
                } catch (Exception e) {
                    request.future().completeExceptionally(e);
                    plugin.getLogger().warning("Failed to load chunk: " + e.getMessage());
                }
            });
        } catch (Exception e) {
            request.future().completeExceptionally(e);
            plugin.getLogger().warning("Failed to load chunk: " + e.getMessage());
        }
    }

    /**
     * Spaces blocking loads by the configured interval in real time, and gives the main thread at
     * least as long to run as the load blocked it (capped).
     */
    private void backOffAfterBlockingLoad(long loadStarted) {
        long finished = System.nanoTime();
        // Counted from the start of the load, less half a tick of jitter, so that on a healthy
        // server the run scheduled one interval later is not skipped.
        long intervalOver = loadStarted + processingIntervalTicks * NANOS_PER_TICK - NANOS_PER_TICK / 2;
        long recovered = finished + Math.min(finished - loadStarted, MAX_BLOCKING_BACKOFF_NANOS);
        nextBlockingLoadNanos = intervalOver - recovered > 0 ? intervalOver : recovered;
    }

    /**
     * Stops processing the queue.
     */
    public void stop() {
        processing.set(false);
        if (processingTask != null) {
            processingTaskCancelled.set(true);
            try {
                processingTask.cancel();
            } catch (Exception ignored) {
                // ignore
            }
            processingTask = null;
        }
    }

    /**
     * Clears all pending chunk load requests.
     * Completes all pending futures exceptionally with a cancellation exception.
     */
    public void clear() {
        ChunkLoadRequest request;
        while ((request = queue.poll()) != null) {
            request.future().completeExceptionally(
                    new java.util.concurrent.CancellationException("Chunk load request cancelled")
            );
        }
    }

    /**
     * Shuts down the queue and clears all requests.
     */
    public void shutdown() {
        stop();
        clear();
        enabled = false;
    }

    private void activateSynchronousFallback(String reason) {
        enabled = false;
        processing.set(false);
        if (schedulerFallbackLogged.compareAndSet(false, true)) {
            plugin.getLogger().warning("Chunk load queue fallback engaged; using immediate synchronous loading. Reason: " + reason);
        }
        ChunkLoadRequest request;
        while ((request = queue.poll()) != null) {
            processChunkLoadImmediate(request);
        }
    }

    private void processChunkLoadImmediate(ChunkLoadRequest request) {
        try {
            World world = request.world();
            int chunkX = request.chunkX();
            int chunkZ = request.chunkZ();
            if (request.existingOnly()) {
                boolean loaded = world.loadChunk(chunkX, chunkZ, false);
                request.future().complete(loaded ? world.getChunkAt(chunkX, chunkZ) : null);
                return;
            }
            world.loadChunk(chunkX, chunkZ);
            request.future().complete(world.getChunkAt(chunkX, chunkZ));
        } catch (Exception e) {
            request.future().completeExceptionally(e);
            plugin.getLogger().warning("Failed to synchronously load chunk after queue fallback: " + e.getMessage());
        }
    }

    /**
     * Represents a chunk load request.
     */
    private record ChunkLoadRequest(
            World world,
            int chunkX,
            int chunkZ,
            boolean existingOnly,
            CompletableFuture<Chunk> future
    ) {}
}
