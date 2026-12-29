package com.skyblockexp.ezrtp.effects;

import java.util.ArrayList;
import java.util.List;

/**
 * Particle positions of the teleport trail animations, relative to the player's feet. Plain Java,
 * because the singleplayer mods compile this same file.
 */
public final class TrailShapes {

    /** Ticks one strand needs to climb from the feet to the top. */
    private static final int RISE_TICKS = 30;

    /** Ticks between two loading frames. */
    public static final int LOADING_FRAME_TICKS = 2;

    /** Points per strand and frame: one per tick, so frames never repeat each other. */
    private static final int TAIL_POINTS = LOADING_FRAME_TICKS;

    private static final double TURN_PER_TICK = 0.32;

    private TrailShapes() {}

    public record Point(double x, double y, double z) {}

    /**
     * The newest points of the strands that spiral up around a waiting player, ending at {@code
     * tick}. Draw one frame every {@link #LOADING_FRAME_TICKS} ticks; the particles' lifetime
     * forms the tail.
     */
    public static List<Point> loading(long tick, int strands, double radius, double height) {
        List<Point> points = new ArrayList<>();
        for (int strand = 0; strand < strands; strand++) {
            double phase = (double) strand / strands;
            for (int tail = 0; tail < TAIL_POINTS; tail++) {
                long then = tick - tail;
                double progress = Math.floorMod(then, (long) RISE_TICKS) / (double) RISE_TICKS + phase;
                progress -= Math.floor(progress);
                double angle = then * TURN_PER_TICK + phase * Math.PI * 2;
                // Narrowing towards the top gives the spiral a cone shape.
                double distance = radius * (1 - 0.35 * progress);
                points.add(
                        new Point(
                                Math.cos(angle) * distance, progress * height, Math.sin(angle) * distance));
            }
        }
        return points;
    }

    /** A ring that rushes outwards on arrival, with a short spiral rising from the middle. */
    public static List<Point> landing(int tick, int duration, double radius) {
        List<Point> points = new ArrayList<>();
        double progress = Math.min(1.0, (tick + 1) / (double) Math.max(1, duration));
        double eased = 1 - Math.pow(1 - progress, 3);
        int ringPoints = 16;
        for (int i = 0; i < ringPoints; i++) {
            double angle = Math.PI * 2 * i / ringPoints;
            points.add(
                    new Point(Math.cos(angle) * radius * eased, 0.1, Math.sin(angle) * radius * eased));
        }
        for (int strand = 0; strand < 3; strand++) {
            double angle = Math.PI * 2 * strand / 3 + progress * Math.PI * 2;
            double distance = 0.7 * (1 - progress);
            points.add(
                    new Point(Math.cos(angle) * distance, progress * 2.4, Math.sin(angle) * distance));
        }
        return points;
    }
}
