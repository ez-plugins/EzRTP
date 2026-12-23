package com.skyblockexp.ezrtp.util.compat;

import org.bukkit.World;

import java.lang.reflect.Method;

/**
 * World height limits across server versions. {@code getMinHeight} only exists on 1.16.5 and
 * later; it is looked up once because searches ask for it for every candidate.
 */
public final class WorldHeightCompat {

    private static final Method MIN_HEIGHT = find("getMinHeight");

    private WorldHeightCompat() {
    }

    public static int minHeight(World world) {
        if (MIN_HEIGHT == null) {
            return 0;
        }
        try {
            return (int) MIN_HEIGHT.invoke(world);
        } catch (ReflectiveOperationException ignored) {
            return 0;
        }
    }

    private static Method find(String name) {
        try {
            return World.class.getMethod(name);
        } catch (NoSuchMethodException ignored) {
            return null;
        }
    }
}
