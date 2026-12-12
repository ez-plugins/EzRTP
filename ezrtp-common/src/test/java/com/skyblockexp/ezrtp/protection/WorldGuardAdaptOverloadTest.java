package com.skyblockexp.ezrtp.protection;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Method;
import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.Test;

class WorldGuardAdaptOverloadTest {

    /** Mimics BukkitAdapter's many one-argument adapt overloads. */
    @SuppressWarnings("unused")
    public static final class FakeAdapter {
        public static Object adapt(Location location) { return null; }
        public static Object adapt(String biome) { return null; }
        public static Object adapt(World world) { return null; }
        public static Object adapt(int value) { return null; }
    }

    @Test
    void selectsWorldOverload() {
        Method m = WorldGuardProtectionProvider.findAdaptWorldMethod(FakeAdapter.class);
        assertEquals(World.class, m.getParameterTypes()[0]);
    }
}
