package com.skyblockexp.ezrtp.teleport;

import com.skyblockexp.ezrtp.config.RandomTeleportSettings;
import com.skyblockexp.ezrtp.platform.PlatformRuntime;
import com.skyblockexp.ezrtp.platform.PlatformScheduler;
import com.skyblockexp.ezrtp.platform.PlatformWorldAccess;
import com.skyblockexp.ezrtp.statistics.RtpStatistics;
import com.skyblockexp.ezrtp.teleport.biome.BiomeLocationCache;
import com.skyblockexp.ezrtp.teleport.biome.RareBiomeRegistry;
import com.skyblockexp.ezrtp.teleport.queue.ChunkLoadQueue;
import com.skyblockexp.ezrtp.teleport.search.BiomeSearchStrategy;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LocationFinderCacheFillTest {

    @Test
    void cacheFillSearchNeverTakesFromTheCache() {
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
        BiomeLocationCache cache = mock(BiomeLocationCache.class);
        when(cache.isEnabled()).thenReturn(true);
        RtpStatistics statistics = mock(RtpStatistics.class);
        LocationFinder finder = new LocationFinder(mock(JavaPlugin.class), statistics, cache,
            mock(RareBiomeRegistry.class), queue, mock(LocationValidator.class), strategy, runtime, null, null);

        YamlConfiguration configuration = new YamlConfiguration();
        configuration.set("biomes.include", List.of("PLAINS"));
        configuration.set("chunk-loading.only-generated-chunks", true);
        configuration.set("fallback-to-cache", true);
        configuration.set("max-attempts", 3);
        RandomTeleportSettings settings =
            RandomTeleportSettings.fromConfiguration(configuration, Logger.getLogger("test"));

        assertNull(finder.generateFreshLocationForCache(world, settings).join());

        verify(cache, never()).get(any(), any(), any());
        verify(cache, never()).getRandomCachedLocation(any(), any(), anyBoolean());
        verify(statistics, never()).recordTimeoutFailure();
    }
}
