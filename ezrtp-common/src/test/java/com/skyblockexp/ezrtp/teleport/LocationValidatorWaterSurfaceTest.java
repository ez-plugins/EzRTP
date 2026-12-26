package com.skyblockexp.ezrtp.teleport;

import com.skyblockexp.ezrtp.config.RandomTeleportSettings;
import com.skyblockexp.ezrtp.unsafe.UnsafeLocationCause;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LocationValidatorWaterSurfaceTest {

    private final LocationValidator validator = new LocationValidator(mock(JavaPlugin.class), null);

    /** Location holds its world weakly; without this the mock can be collected mid-test. */
    private static World loadedWorld;

    @Test
    void rejectsWaterSurfaceWhenEnabled() {
        assertEquals(Optional.of(UnsafeLocationCause.LIQUID_SURFACE),
            validator.checkSafety(locationOn(Material.WATER), settings(true)));
    }

    @Test
    void keepsWaterSurfaceByDefault() {
        assertEquals(Optional.empty(), validator.checkSafety(locationOn(Material.WATER), settings(false)));
    }

    @Test
    void rejectsHazardsThePlayerWouldStandIn() {
        for (Material hazard : new Material[] {Material.FIRE, Material.SOUL_FIRE, Material.CAMPFIRE}) {
            for (int y : new int[] {63, 64}) {
                Location location = locationOn(Material.NETHERRACK);
                Block block = block(hazard);
                // doReturn: when() would run the existing answer with a null location.
                org.mockito.Mockito.doReturn(block).when(location.getWorld()).getBlockAt(
                    org.mockito.ArgumentMatchers.argThat((Location at) -> at != null && at.getBlockY() == y));
                RandomTeleportSettings settings = settings(false, hazard);

                assertEquals(Optional.of(UnsafeLocationCause.UNSAFE_BLOCK),
                    validator.checkSafety(location, settings), hazard + " at y=" + y);
            }
        }
    }

    @Test
    void rejectsSpotsInsideSolidBlocks() {
        for (int y : new int[] {63, 64}) {
            Location location = locationOn(Material.NETHERRACK);
            Block rock = block(Material.STONE);
            org.mockito.Mockito.doReturn(rock).when(location.getWorld()).getBlockAt(
                org.mockito.ArgumentMatchers.argThat((Location at) -> at != null && at.getBlockY() == y));

            assertEquals(Optional.of(UnsafeLocationCause.NO_HEADROOM),
                validator.checkSafety(location, settings(false)), "stone at y=" + y);
        }
    }

    @Test
    void rejectsTheTopOfTheNetherRoof() {
        Location location = locationOn(Material.NETHERRACK);
        World world = location.getWorld();
        when(world.getEnvironment()).thenReturn(World.Environment.NETHER);
        location.setY(128);

        assertEquals(Optional.of(UnsafeLocationCause.OUT_OF_BOUNDS),
            validator.checkSafety(location, settings(false)));
    }

    private static RandomTeleportSettings settings(boolean rejectSurface, Material... unsafe) {
        YamlConfiguration configuration = new YamlConfiguration();
        configuration.set("safety.water.reject-surface", rejectSurface);
        configuration.set("unsafe-blocks", java.util.Arrays.stream(unsafe).map(Enum::name).toList());
        return RandomTeleportSettings.fromConfiguration(configuration, Logger.getLogger("test"));
    }

    private static Location locationOn(Material below) {
        World world = mock(World.class);
        loadedWorld = world;
        when(world.getEnvironment()).thenReturn(World.Environment.NORMAL);
        when(world.getMaxHeight()).thenReturn(320);
        Block ground = block(below);
        Block air = block(Material.AIR);
        when(world.getBlockAt(anyInt(), anyInt(), anyInt())).thenReturn(air);
        when(world.getBlockAt(0, 62, 0)).thenReturn(ground);
        when(world.getBlockAt(org.mockito.ArgumentMatchers.any(Location.class)))
            .thenAnswer(invocation -> ((Location) invocation.getArgument(0)).getBlockY() == 62 ? ground : air);
        return new Location(world, 0.5, 63, 0.5);
    }

    private static Block block(Material type) {
        Block block = mock(Block.class);
        when(block.getType()).thenReturn(type);
        when(block.isPassable()).thenReturn(!type.isSolid());
        return block;
    }
}
