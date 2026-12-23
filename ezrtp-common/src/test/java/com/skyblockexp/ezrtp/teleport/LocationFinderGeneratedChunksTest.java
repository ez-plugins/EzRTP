package com.skyblockexp.ezrtp.teleport;
import com.skyblockexp.ezrtp.config.RandomTeleportSettings;
import com.skyblockexp.ezrtp.platform.PlatformRuntime;
import com.skyblockexp.ezrtp.platform.PlatformScheduler;
import com.skyblockexp.ezrtp.platform.PlatformWorldAccess;
import com.skyblockexp.ezrtp.statistics.RtpStatistics;
import com.skyblockexp.ezrtp.teleport.biome.BiomeLocationCache;
import com.skyblockexp.ezrtp.teleport.queue.ChunkLoadQueue;
import com.skyblockexp.ezrtp.teleport.search.BiomeSearchStrategy;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.Test;

import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LocationFinderGeneratedChunksTest {

    @Test
    void ungeneratedChunksAreNeverLoaded() {
        World world = mock(World.class);
        when(world.getName()).thenReturn("world");
        ChunkLoadQueue queue = mock(ChunkLoadQueue.class);
        when(queue.isEnabled()).thenReturn(true);
        BiomeSearchStrategy strategy = mock(BiomeSearchStrategy.class);
        when(strategy.generateCandidateCoordinates(any(), anyInt(), anyInt(), anyInt(), anyInt(), any(), any()))
            .thenReturn(new int[] {160, 160});
        PlatformScheduler scheduler = mock(PlatformScheduler.class);
        doAnswer(invocation -> {
            ((Runnable) invocation.getArgument(3)).run();
            return null;
        }).when(scheduler).executeRegion(any(), anyInt(), anyInt(), any());
        PlatformRuntime runtime = mock(PlatformRuntime.class);
        when(runtime.scheduler()).thenReturn(scheduler);
        when(runtime.worldAccess()).thenReturn(mock(PlatformWorldAccess.class));
        LocationFinder finder = new LocationFinder(mock(JavaPlugin.class), mock(RtpStatistics.class),
            mock(BiomeLocationCache.class), mock(com.skyblockexp.ezrtp.teleport.biome.RareBiomeRegistry.class),
            queue, mock(LocationValidator.class), strategy, runtime, null, null);

        YamlConfiguration configuration = new YamlConfiguration();
        configuration.set("chunk-loading.only-generated-chunks", true);
        configuration.set("max-attempts", 3);
        RandomTeleportSettings settings =
            RandomTeleportSettings.fromConfiguration(configuration, Logger.getLogger("test"));
        assertTrue(settings.getChunkLoadingSettings().isOnlyGeneratedChunks());

        com.skyblockexp.ezrtp.unsafe.UnsafeLocationMonitor monitor =
            mock(com.skyblockexp.ezrtp.unsafe.UnsafeLocationMonitor.class);
        finder.setUnsafeLocationMonitor(monitor);
        assertFalse(finder.findSafeLocationAsync(world, settings).join().location().isPresent());
        verify(monitor, org.mockito.Mockito.times(3))
            .recordRejection(com.skyblockexp.ezrtp.unsafe.UnsafeLocationCause.NOT_GENERATED);
        verify(queue, never()).requestChunkLoad(any(), anyInt(), anyInt());
        verify(world, never()).loadChunk(anyInt(), anyInt());

        // Half-generated chunks count as generated on Spigot: the queue answers null for them,
        // and the search moves on to the next pick.
        when(world.isChunkGenerated(anyInt(), anyInt())).thenReturn(true);
        when(queue.requestExistingChunkLoad(any(), anyInt(), anyInt()))
            .thenReturn(java.util.concurrent.CompletableFuture.completedFuture(null));
        assertFalse(finder.findSafeLocationAsync(world, settings).join().location().isPresent());
        verify(queue, org.mockito.Mockito.times(3 * 8)).requestExistingChunkLoad(any(), anyInt(), anyInt());
        verify(queue, never()).requestChunkLoad(any(), anyInt(), anyInt());
    }

    @Test
    void cachedBiomeLocationIsLoadedBeforeItIsChecked() {
        World world = mock(World.class);
        ChunkLoadQueue queue = mock(ChunkLoadQueue.class);
        java.util.concurrent.CompletableFuture<org.bukkit.Chunk> load =
            new java.util.concurrent.CompletableFuture<>();
        when(queue.requestChunkLoad(world, 10, 10)).thenReturn(load);
        PlatformScheduler scheduler = mock(PlatformScheduler.class);
        doAnswer(invocation -> {
            ((Runnable) invocation.getArgument(3)).run();
            return null;
        }).when(scheduler).executeRegion(any(), anyInt(), anyInt(), any());
        PlatformRuntime runtime = mock(PlatformRuntime.class);
        when(runtime.scheduler()).thenReturn(scheduler);
        BiomeLocationCache cache = mock(BiomeLocationCache.class);
        when(cache.isEnabled()).thenReturn(true);
        org.bukkit.Location cached = new org.bukkit.Location(world, 160, 70, 160);
        when(cache.get(any(), any(), any())).thenReturn(cached);
        LocationValidator validator = mock(LocationValidator.class);
        when(validator.isSafe(any(), any())).thenReturn(true);
        LocationFinder finder = new LocationFinder(mock(JavaPlugin.class), mock(RtpStatistics.class),
            cache, mock(com.skyblockexp.ezrtp.teleport.biome.RareBiomeRegistry.class),
            queue, validator, mock(BiomeSearchStrategy.class), runtime, null, null);
        YamlConfiguration configuration = new YamlConfiguration();
        configuration.set("biomes.include", java.util.List.of("PLAINS"));
        RandomTeleportSettings settings =
            RandomTeleportSettings.fromConfiguration(configuration, Logger.getLogger("test"));

        java.util.concurrent.CompletableFuture<SearchResult> result =
            finder.findSafeLocationAsync(world, settings);

        verify(validator, never()).isSafe(any(), any());
        load.complete(mock(org.bukkit.Chunk.class));
        assertTrue(result.join().cacheHit());
    }
}
