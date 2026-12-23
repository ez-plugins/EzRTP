package com.skyblockexp.ezrtp.util;

import com.sun.management.GarbageCollectionNotificationInfo;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.lang.management.MemoryUsage;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import javax.management.ListenerNotFoundException;
import javax.management.NotificationEmitter;
import javax.management.NotificationListener;
import javax.management.openmbean.CompositeData;

/**
 * How much heap is really available to new allocations.
 *
 * <p>The momentary {@code maxMemory - used} counts everything the garbage collector has not
 * reclaimed yet as used. On a busy server the old generation can fill with garbage for a few
 * seconds before a mixed or full collection clears it, so a healthy server looks full. Two things
 * correct for that: eden is counted as available, and {@link #start()} records what was left after
 * recent collections. The lowest of those is what the heap has recently been shown to shrink to.
 * A heap that stays full after every collection still reports as full.
 */
public final class HeapHeadroom {

    private static final long WINDOW_NANOS = TimeUnit.SECONDS.toNanos(60);

    private static final List<MemoryPoolMXBean> EDEN_POOLS = ManagementFactory.getMemoryPoolMXBeans().stream()
            .filter(pool -> pool.getType() == MemoryType.HEAP && pool.getName().contains("Eden"))
            .toList();

    private static final Samples SAMPLES = new Samples(WINDOW_NANOS);
    private static final List<NotificationEmitter> EMITTERS = new ArrayList<>();
    private static NotificationListener listener;

    private HeapHeadroom() {
    }

    /** Starts recording heap usage after each collection. Safe to call more than once. */
    public static synchronized void start() {
        if (listener != null) {
            return;
        }
        try {
            Set<String> heapPools = ManagementFactory.getMemoryPoolMXBeans().stream()
                    .filter(pool -> pool.getType() == MemoryType.HEAP)
                    .map(MemoryPoolMXBean::getName)
                    .collect(Collectors.toSet());
            listener = (notification, handback) -> {
                if (!GarbageCollectionNotificationInfo.GARBAGE_COLLECTION_NOTIFICATION
                        .equals(notification.getType())) {
                    return;
                }
                GarbageCollectionNotificationInfo info = GarbageCollectionNotificationInfo
                        .from((CompositeData) notification.getUserData());
                long used = info.getGcInfo().getMemoryUsageAfterGc().entrySet().stream()
                        .filter(entry -> heapPools.contains(entry.getKey()))
                        .map(entry -> entry.getValue())
                        .mapToLong(MemoryUsage::getUsed)
                        .sum();
                SAMPLES.add(used, System.nanoTime());
            };
            for (GarbageCollectorMXBean collector : ManagementFactory.getGarbageCollectorMXBeans()) {
                if (collector instanceof NotificationEmitter emitter) {
                    emitter.addNotificationListener(listener, null, null);
                    EMITTERS.add(emitter);
                }
            }
        } catch (RuntimeException | LinkageError ex) {
            // JVM without GC notifications: the momentary figure is used on its own.
            listener = null;
        }
    }

    /** Stops recording, so a plugin reload does not leave listeners behind. */
    public static synchronized void stop() {
        for (NotificationEmitter emitter : EMITTERS) {
            try {
                emitter.removeNotificationListener(listener);
            } catch (ListenerNotFoundException ignored) {
                // Already gone.
            }
        }
        EMITTERS.clear();
        listener = null;
        SAMPLES.clear();
    }

    public static long availableBytes() {
        Runtime runtime = Runtime.getRuntime();
        long max = runtime.maxMemory();
        long momentary = available(max, runtime.totalMemory(), runtime.freeMemory(), edenUsedBytes());
        long floor = SAMPLES.lowest(System.nanoTime());
        return floor < 0 ? momentary : Math.max(momentary, max - floor);
    }

    static long available(long max, long total, long free, long edenUsed) {
        return Math.min(max, free + (max - total) + Math.max(0L, edenUsed));
    }

    private static long edenUsedBytes() {
        long used = 0L;
        for (MemoryPoolMXBean pool : EDEN_POOLS) {
            if (pool.isValid()) {
                used += pool.getUsage().getUsed();
            }
        }
        return used;
    }

    /** Heap use after recent collections. The newest sample is kept however old it is. */
    static final class Samples {

        private record Sample(long used, long at) {
        }

        private final long windowNanos;
        private final Deque<Sample> samples = new ArrayDeque<>();

        Samples(long windowNanos) {
            this.windowNanos = windowNanos;
        }

        synchronized void add(long used, long now) {
            // Older samples that are not lower can never be the minimum again.
            while (!samples.isEmpty() && samples.peekLast().used() >= used) {
                samples.pollLast();
            }
            samples.addLast(new Sample(used, now));
        }

        /** Lowest use within the window, or -1 when nothing has been recorded. */
        synchronized long lowest(long now) {
            while (samples.size() > 1 && now - samples.peekFirst().at() > windowNanos) {
                samples.pollFirst();
            }
            return samples.isEmpty() ? -1L : samples.peekFirst().used();
        }

        synchronized void clear() {
            samples.clear();
        }
    }
}
