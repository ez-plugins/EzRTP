package com.skyblockexp.ezrtp.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HeapHeadroomTest {

    @Test
    void countsEdenAsAvailable() {
        assertEquals(1100, HeapHeadroom.available(2000, 2000, 300, 800));
    }

    @Test
    void countsUncommittedHeapAsAvailable() {
        assertEquals(1600, HeapHeadroom.available(2000, 500, 100, 0));
    }

    @Test
    void neverReportsMoreThanTheMaximum() {
        assertEquals(2000, HeapHeadroom.available(2000, 1000, 900, 500));
    }

    @Test
    void reportsNothingBeforeTheFirstCollection() {
        assertEquals(-1, new HeapHeadroom.Samples(60).lowest(0));
    }

    @Test
    void garbageBuildingUpDoesNotHideAnEarlierLowPoint() {
        HeapHeadroom.Samples samples = new HeapHeadroom.Samples(60);
        samples.add(600, 0);
        samples.add(1400, 10);
        samples.add(2000, 20);

        assertEquals(600, samples.lowest(30));
    }

    @Test
    void forgetsLowPointsOutsideTheWindow() {
        HeapHeadroom.Samples samples = new HeapHeadroom.Samples(60);
        samples.add(600, 0);
        samples.add(1900, 50);
        samples.add(2000, 70);

        assertEquals(1900, samples.lowest(80));
    }

    @Test
    void keepsTheNewestSampleWhenNoCollectionFollows() {
        HeapHeadroom.Samples samples = new HeapHeadroom.Samples(60);
        samples.add(600, 0);

        assertEquals(600, samples.lowest(10_000));
    }

    @Test
    void canBeStartedAndStoppedRepeatedly() {
        HeapHeadroom.start();
        HeapHeadroom.start();
        System.gc();
        HeapHeadroom.stop();
        HeapHeadroom.stop();
    }

    @Test
    void readsTheRunningHeap() {
        long available = HeapHeadroom.availableBytes();

        assertTrue(available > 0 && available <= Runtime.getRuntime().maxMemory());
    }
}
