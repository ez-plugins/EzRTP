package com.skyblockexp.ezrtp.teleport.biome;

import com.skyblockexp.ezrtp.config.RandomTeleportSettings;
import com.skyblockexp.ezrtp.platform.PlatformScheduler;
import com.skyblockexp.ezrtp.platform.PlatformTask;
import com.skyblockexp.ezrtp.teleport.RandomTeleportService;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Logger;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BiomeCacheWarmupTest {

    @Test
    void failedSearchesDoNotEndTheWarmup() {
        JavaPlugin plugin = mock(JavaPlugin.class);
        when(plugin.getLogger()).thenReturn(Logger.getLogger("BiomeCacheWarmupTest"));
        PlatformScheduler scheduler = mock(PlatformScheduler.class);
        doAnswer(invocation -> {
            ((Runnable) invocation.getArgument(0)).run();
            return mock(PlatformTask.class);
        }).when(scheduler).executeGlobalDelayed(any(), anyLong());
        doAnswer(invocation -> {
            ((Runnable) invocation.getArgument(0)).run();
            return null;
        }).when(scheduler).executeGlobal(any());
        World world = mock(World.class);
        when(world.getName()).thenReturn("world");
        RandomTeleportService service = mock(RandomTeleportService.class);
        when(service.generateFreshLocationForCache(any(), any()))
            .thenReturn(CompletableFuture.completedFuture(null))
            .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("boom")))
            .thenReturn(CompletableFuture.completedFuture(null));
        YamlConfiguration configuration = new YamlConfiguration();
        configuration.set("biomes.include", List.of("PLAINS"));
        RandomTeleportSettings settings =
            RandomTeleportSettings.fromConfiguration(configuration, Logger.getLogger("test"));

        new BiomeLocationCache(plugin, 16, 3, 10, null, scheduler).startWarmup(world, settings, service);

        verify(service, times(3)).generateFreshLocationForCache(world, settings);
    }

    @Test
    void foundLocationIsKeptWhenShutdownStopsTheWarmup() {
        JavaPlugin plugin = mock(JavaPlugin.class);
        when(plugin.getLogger()).thenReturn(Logger.getLogger("BiomeCacheWarmupTest"));
        when(plugin.isEnabled()).thenReturn(true);
        PlatformScheduler scheduler = mock(PlatformScheduler.class);
        doAnswer(invocation -> {
            ((Runnable) invocation.getArgument(0)).run();
            return mock(PlatformTask.class);
        }).when(scheduler).executeGlobalDelayed(any(), anyLong());
        doThrow(new IllegalStateException("disabled")).when(scheduler).executeGlobal(any());
        World world = mock(World.class);
        when(world.getName()).thenReturn("world");
        Location location = mock(Location.class);
        RandomTeleportService service = mock(RandomTeleportService.class);
        when(service.generateFreshLocationForCache(any(), any()))
            .thenReturn(CompletableFuture.completedFuture(location));
        YamlConfiguration configuration = new YamlConfiguration();
        configuration.set("biomes.include", List.of("PLAINS"));
        RandomTeleportSettings settings =
            RandomTeleportSettings.fromConfiguration(configuration, Logger.getLogger("test"));
        BiomeLocationCache cache = spy(new BiomeLocationCache(plugin, 16, 3, 10, null, scheduler));
        doNothing().when(cache).cache(location);

        cache.startWarmup(world, settings, service);

        verify(cache).cache(location);
        verify(service, times(1)).generateFreshLocationForCache(world, settings);
    }
}
