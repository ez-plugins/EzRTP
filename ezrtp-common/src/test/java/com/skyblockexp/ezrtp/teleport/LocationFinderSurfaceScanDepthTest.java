package com.skyblockexp.ezrtp.teleport;

import com.skyblockexp.ezrtp.config.biome.BiomePreCacheSettings;
import com.skyblockexp.ezrtp.config.biome.BiomeSearchSettings;
import com.skyblockexp.ezrtp.config.teleport.ChunkLoadingSettings;
import com.skyblockexp.ezrtp.config.biome.ChunkyIntegrationSettings;
import com.skyblockexp.ezrtp.config.effects.CountdownBossBarSettings;
import com.skyblockexp.ezrtp.config.effects.CountdownParticleSettings;
import com.skyblockexp.ezrtp.config.teleport.OnJoinTeleportSettings;
import com.skyblockexp.ezrtp.config.effects.ParticleSettings;
import com.skyblockexp.ezrtp.config.safety.ProtectionSettings;
import com.skyblockexp.ezrtp.config.RandomTeleportSettings;
import com.skyblockexp.ezrtp.config.teleport.TeleportMessages;
import com.skyblockexp.ezrtp.config.biome.RareBiomeOptimizationSettings;
import com.skyblockexp.ezrtp.config.safety.SafetySettings;
import com.skyblockexp.ezrtp.config.teleport.SearchPattern;
import com.skyblockexp.ezrtp.platform.PlatformRuntime;
import com.skyblockexp.ezrtp.platform.PlatformScheduler;
import com.skyblockexp.ezrtp.platform.PlatformWorldAccess;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LocationFinderSurfaceScanDepthTest {

    @Test
    void deepOceanSearchWindowExpandsWhenDepthIsIncreased() throws Exception {
        LocationFinder finder = createLocationFinder();
        Method method = LocationFinder.class.getDeclaredMethod(
            "resolveSearchMinY", World.class, int.class, int.class, RandomTeleportSettings.class);
        method.setAccessible(true);

        World world = mock(World.class);
        when(world.getEnvironment()).thenReturn(World.Environment.NORMAL);
        int defaultWindowMinY = (Integer) method.invoke(finder, world, 100, 0, buildSettingsWithSurfaceScanDepth(20));
        int deepWindowMinY = (Integer) method.invoke(finder, world, 100, 0, buildSettingsWithSurfaceScanDepth(30));

        assertEquals(80, defaultWindowMinY, "20 should preserve historical 20-block scan behavior");
        assertEquals(70, deepWindowMinY, "30 should allow deeper scan for deep-ocean style candidates");
    }

    @Test
    void tallColumnWindowUsesConservativeUpperBound() throws Exception {
        LocationFinder finder = createLocationFinder();
        Method method = LocationFinder.class.getDeclaredMethod(
            "resolveSearchMinY", World.class, int.class, int.class, RandomTeleportSettings.class);
        method.setAccessible(true);

        World world = mock(World.class);
        when(world.getEnvironment()).thenReturn(World.Environment.NORMAL);
        int boundedMinY = (Integer) method.invoke(finder, world, 220, 0, buildSettingsWithSurfaceScanDepth(10_000));

        assertEquals(92, boundedMinY, "Extremely large configured depth should be clamped to a conservative maximum");
    }

    @Test
    void netherRoofStartKeepsExistingShallowRecoveryWindow() throws Exception {
        LocationFinder finder = createLocationFinder();
        Method method = LocationFinder.class.getDeclaredMethod(
            "resolveSearchMinY", World.class, int.class, int.class, RandomTeleportSettings.class);
        method.setAccessible(true);

        World world = mock(World.class);
        when(world.getEnvironment()).thenReturn(World.Environment.NETHER);
        RandomTeleportSettings settings = buildSettingsWithSurfaceScanDepth(20, 20);

        int searchMinY = (Integer) method.invoke(finder, world, 126, 0, settings);

        assertEquals(106, searchMinY, "Nether roof candidates should still scan 20 blocks by default override values");
    }

    @Test
    void netherRoofStartExpandsRecoveryWindowForDeeperFloor() throws Exception {
        LocationFinder finder = createLocationFinder();
        Method method = LocationFinder.class.getDeclaredMethod(
            "resolveSearchMinY", World.class, int.class, int.class, RandomTeleportSettings.class);
        method.setAccessible(true);

        World world = mock(World.class);
        when(world.getEnvironment()).thenReturn(World.Environment.NETHER);
        RandomTeleportSettings settings = buildSettingsWithSurfaceScanDepth(20, 64);

        int searchMinY = (Integer) method.invoke(finder, world, 126, 0, settings);

        assertEquals(62, searchMinY, "Nether-specific depth should include deep floors that are below the legacy 20-block window");
    }

    @Test
    void endWorldUsesOverworldSurfaceScanDepth() throws Exception {
        LocationFinder finder = createLocationFinder();
        Method method = LocationFinder.class.getDeclaredMethod(
            "resolveSearchMinY", World.class, int.class, int.class, RandomTeleportSettings.class);
        method.setAccessible(true);

        World world = mock(World.class);
        when(world.getEnvironment()).thenReturn(World.Environment.THE_END);
        RandomTeleportSettings settings = buildSettingsWithSurfaceScanDepth(30, 64);

        int searchMinY = (Integer) method.invoke(finder, world, 100, 0, settings);

        assertEquals(70, searchMinY, "The End should use the main surface scan depth to match non-nether RTP behavior");
    }

    @Test
    void resolveSurfaceScanDepthUsesNetherOverrideOnlyInNether() throws Exception {
        LocationFinder finder = createLocationFinder();
        Method method = LocationFinder.class.getDeclaredMethod(
            "resolveSurfaceScanDepth", World.class, RandomTeleportSettings.class);
        method.setAccessible(true);

        RandomTeleportSettings settings = buildSettingsWithSurfaceScanDepth(24, 64);
        World overworld = mock(World.class);
        World nether = mock(World.class);
        World end = mock(World.class);
        when(overworld.getEnvironment()).thenReturn(World.Environment.NORMAL);
        when(nether.getEnvironment()).thenReturn(World.Environment.NETHER);
        when(end.getEnvironment()).thenReturn(World.Environment.THE_END);

        int overworldDepth = (Integer) method.invoke(finder, overworld, settings);
        int netherDepth = (Integer) method.invoke(finder, nether, settings);
        int endDepth = (Integer) method.invoke(finder, end, settings);

        assertEquals(24, overworldDepth, "Overworld should use safety.recovery.max-surface-scan-depth");
        assertEquals(64, netherDepth, "Nether should use safety.recovery.max-surface-scan-depth-nether");
        assertEquals(24, endDepth, "The End should keep using safety.recovery.max-surface-scan-depth");
    }

    @Test
    void emptyColumnsAreRecordedWithTheirReason() throws Exception {
        assertEquals("NO_GROUND", emptyCauseOfColumn(Material.AIR));
        assertEquals("LIQUID", emptyCauseOfColumn(Material.WATER));
        assertEquals("LAVA", emptyCauseOfColumn(Material.LAVA));
        assertEquals("NO_HEADROOM", emptyCauseOfColumn(Material.STONE));
    }

    @Test
    void columnUnderCanopyFallsBackToAnotherColumnOfTheChunk() throws Exception {
        org.bukkit.block.Block air = blockOf(Material.AIR);
        org.bukkit.block.Block leaves = blockOf(Material.JUNGLE_LEAVES);
        org.bukkit.block.Block ground = blockOf(Material.STONE);
        when(air.isPassable()).thenReturn(true);
        when(air.getRelative(org.bukkit.block.BlockFace.UP)).thenReturn(air);
        when(ground.getRelative(org.bukkit.block.BlockFace.UP)).thenReturn(air);
        when(ground.getY()).thenReturn(99);
        World world = mock(World.class);
        when(world.getEnvironment()).thenReturn(World.Environment.NORMAL);
        when(world.getBlockAt(anyInt(), anyInt(), anyInt())).thenAnswer(call -> {
            boolean picked = (int) call.getArgument(0) == 32 && (int) call.getArgument(2) == 32;
            int y = call.getArgument(1);
            if (picked) {
                return y == 100 ? leaves : air;
            }
            return y == 99 ? ground : air;
        });
        LocationFinder finder = createLocationFinder(100);
        Method method = LocationFinder.class.getDeclaredMethod(
            "resolveInChunk", World.class, int.class, int.class, RandomTeleportSettings.class,
            LocationFinder.ColumnBounds.class, java.util.function.Consumer.class);
        method.setAccessible(true);
        java.util.function.Consumer<Object> onEmpty = value -> { };

        org.bukkit.Location found = (org.bukkit.Location) method.invoke(
            finder, world, 32, 32, buildSettingsWithSurfaceScanDepth(20), null, onEmpty);

        assertEquals(36.5, found.getX(), "first other column of the same chunk");
        assertEquals(32.5, found.getZ());
    }

    @Test
    void nearbyColumnsStayInsideTheSearchArea() {
        LocationFinder.ColumnBounds bounds = new LocationFinder.ColumnBounds(0, 0, 100, 1000);

        assertTrue(bounds.allows(500, 0, 504, 0));
        assertFalse(bounds.allows(100, 0, 96, 0), "closer than the minimum radius");
        assertFalse(bounds.allows(1000, 0, 1004, 0), "beyond the maximum radius");
        assertTrue(bounds.allows(900, 900, 896, 900), "corner of a square pattern");
    }

    private static org.bukkit.block.Block blockOf(Material material) {
        org.bukkit.block.Block block = mock(org.bukkit.block.Block.class);
        when(block.getType()).thenReturn(material);
        return block;
    }

    private static String emptyCauseOfColumn(Material material) throws Exception {
        Method method = LocationFinder.class.getDeclaredMethod(
            "findPassableLocation", World.class, int.class, int.class, int.class, int.class,
            RandomTeleportSettings.class, java.util.function.Consumer.class);
        method.setAccessible(true);
        org.bukkit.block.Block block = mock(org.bukkit.block.Block.class);
        when(block.getType()).thenReturn(material);
        when(block.getRelative(org.bukkit.block.BlockFace.UP)).thenReturn(block);
        World world = mock(World.class);
        when(world.getBlockAt(org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt(),
            org.mockito.ArgumentMatchers.anyInt())).thenReturn(block);
        Object[] cause = new Object[1];
        java.util.function.Consumer<Object> onEmpty = value -> cause[0] = value;

        method.invoke(createLocationFinder(), world, 0, 0, 100, 0, buildSettingsWithSurfaceScanDepth(20), onEmpty);

        return ((Enum<?>) cause[0]).name();
    }

    private static RandomTeleportSettings buildSettingsWithSurfaceScanDepth(int depth) {
        return buildSettingsWithSurfaceScanDepth(depth, 128);
    }

    private static RandomTeleportSettings buildSettingsWithSurfaceScanDepth(int depth, int netherDepth) {
        SafetySettings safety = new SafetySettings(false, true, 6, depth, netherDepth, Material.DIRT);
        return new RandomTeleportSettings(
            null, "world", 0, 0, 100, 1000, 10, false,
            Collections.emptySet(), TeleportMessages.defaultMessages(), ParticleSettings.disabled(),
            OnJoinTeleportSettings.fromConfiguration(null), CountdownBossBarSettings.disabled(), CountdownParticleSettings.disabled(),
            0.0D, 0, true, false, null, null, Collections.emptySet(), Collections.emptySet(),
            new ProtectionSettings(false, Collections.emptyList()), BiomePreCacheSettings.disabled(), RareBiomeOptimizationSettings.disabled(),
            ChunkLoadingSettings.defaults(), true, BiomeSearchSettings.defaults(), true, true, safety, SearchPattern.RANDOM,
            ChunkyIntegrationSettings.defaults()
        );
    }

    private static LocationFinder createLocationFinder() {
        return createLocationFinder(0);
    }

    private static LocationFinder createLocationFinder(int surfaceY) {
        JavaPlugin plugin = mock(JavaPlugin.class);
        PlatformRuntime platformRuntime = mock(PlatformRuntime.class);
        PlatformScheduler scheduler = mock(PlatformScheduler.class);
        PlatformWorldAccess worldAccess = mock(PlatformWorldAccess.class);
        when(platformRuntime.scheduler()).thenReturn(scheduler);
        when(platformRuntime.worldAccess()).thenReturn(worldAccess);
        when(worldAccess.getSurfaceY(org.mockito.ArgumentMatchers.any(), anyInt(), anyInt())).thenReturn(surfaceY);

        return new LocationFinder(
            plugin,
            mock(com.skyblockexp.ezrtp.statistics.RtpStatistics.class),
            mock(com.skyblockexp.ezrtp.teleport.biome.BiomeLocationCache.class),
            mock(com.skyblockexp.ezrtp.teleport.biome.RareBiomeRegistry.class),
            mock(com.skyblockexp.ezrtp.teleport.queue.ChunkLoadQueue.class),
            mock(LocationValidator.class),
            mock(com.skyblockexp.ezrtp.teleport.search.BiomeSearchStrategy.class),
            platformRuntime,
            null,
            null
        );
    }
}
