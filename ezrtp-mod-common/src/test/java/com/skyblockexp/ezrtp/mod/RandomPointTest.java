package com.skyblockexp.ezrtp.mod;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

class RandomPointTest {

    @Test
    void pointsStayInsideTheRing() {
        Random random = new Random(1);
        for (int i = 0; i < 10_000; i++) {
            RandomPoint point = RandomPoint.inRing(random, 1000, -2000, 500, 800);
            double distance = Math.hypot(point.x() - 1000, point.z() + 2000);
            // Rounding to whole blocks can move a point by less than one block.
            assertTrue(distance >= 499 && distance <= 801, "distance " + distance);
        }
    }
}
