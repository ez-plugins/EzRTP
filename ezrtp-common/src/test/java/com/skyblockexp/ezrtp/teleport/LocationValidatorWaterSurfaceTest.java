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

    @Test
    void rejectsWaterSurfaceWhenEnabled() {
        assertEquals(Optional.of(UnsafeLocationCause.LIQUID_SURFACE),
            validator.checkSafety(locationOn(Material.WATER), settings(true)));
    }

    @Test
    void keepsWaterSurfaceByDefault() {
        assertEquals(Optional.empty(), validator.checkSafety(locationOn(Material.WATER), settings(false)));
    }

    private static RandomTeleportSettings settings(boolean rejectSurface) {
        YamlConfiguration configuration = new YamlConfiguration();
        configuration.set("safety.water.reject-surface", rejectSurface);
        return RandomTeleportSettings.fromConfiguration(configuration, Logger.getLogger("test"));
    }

    private static Location locationOn(Material below) {
        World world = mock(World.class);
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
        return block;
    }
}
