package com.skyblockexp.ezrtp.mod;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.skyblockexp.ezrtp.effects.TrailShapes;
import org.junit.jupiter.api.Test;

class TrailShapesTest {

    @Test
    void loadingStaysAroundThePlayer() {
        for (int tick = 0; tick < 100; tick++) {
            for (TrailShapes.Point point : TrailShapes.loading(tick, 2, 0.9, 2.0)) {
                assertTrue(Math.hypot(point.x(), point.z()) <= 0.9 + 1e-9);
                assertTrue(point.y() >= 0 && point.y() < 2.0, "height " + point.y());
            }
        }
    }

    @Test
    void landingRingGrowsToTheRadius() {
        TrailShapes.Point first = TrailShapes.landing(0, 20, 2.5).get(0);
        TrailShapes.Point last = TrailShapes.landing(19, 20, 2.5).get(0);
        assertTrue(first.x() < last.x());
        assertEquals(2.5, last.x(), 1e-9);
    }
}
