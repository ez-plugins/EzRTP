package com.skyblockexp.ezrtp.mod;

import java.util.Random;

/** Picks block columns in a ring around a center. */
public record RandomPoint(int x, int z) {

    /** A point spread evenly by area between {@code minRadius} and {@code maxRadius}. */
    public static RandomPoint inRing(
            Random random, int centerX, int centerZ, int minRadius, int maxRadius) {
        double min = (double) minRadius * minRadius;
        double max = (double) maxRadius * maxRadius;
        double radius = Math.sqrt(min + random.nextDouble() * (max - min));
        double angle = random.nextDouble() * Math.PI * 2;
        return new RandomPoint(
                centerX + (int) Math.round(Math.cos(angle) * radius),
                centerZ + (int) Math.round(Math.sin(angle) * radius));
    }
}
