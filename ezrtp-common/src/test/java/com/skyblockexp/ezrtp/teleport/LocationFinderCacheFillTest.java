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
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LocationFinderCacheFillTest {

    private final JavaPlugin plugin = mock(JavaPlugin.class);
    private final World world = mock(World.class);
    private final BiomeLocationCache cache = mock(BiomeLocationCache.class);
    private final RtpStatistics statistics = mock(RtpStatistics.class);
    private final LocationValidator validator = mock(LocationValidator.class);
    private final PlatformWorldAccess worldAccess = mock(PlatformWorldAccess.class);

    @Test
    void cacheFillSearchNeverTakesFromTheCache() {
        LocationFinder finder = finder(null);
        RandomTeleportSettings settings = settings(Map.of("fallback-to-cache", true));

        assertNull(finder.generateFreshLocationForCache(world, settings).join());

        verify(cache, never()).get(any(), any(), any());
        verify(cache, never()).getRandomCachedLocation(any(), any(), anyBoolean());
        verify(statistics, never()).recordTimeoutFailure();
    }

    @Test
    void onlyPlayerSearchesCountExhaustionAsFailure() {
        candidatesAreInTheWrongBiome();
        LocationFinder finder = finder(null);
        RandomTeleportSettings settings = settings(Map.of("biomes.search.min-biome-attempts", 1));

        finder.generateFreshLocationForCache(world, settings).join();
        verify(statistics, never()).recordTimeoutFailure();
        verify(statistics, never()).recordBiomeFailure(any());

        finder.findSafeLocationAsync(world, settings).join();
        verify(statistics).recordTimeoutFailure();
        verify(statistics).recordBiomeFailure(settings.getBiomeInclude().iterator().next());
    }

    @Test
    void exhaustionWithOnlyAnExcludeListNamesNoBiome() {
        candidatesAreInTheWrongBiome();
        YamlConfiguration configuration = baseConfiguration();
        configuration.set("biomes.include", null);
        configuration.set("biomes.exclude", List.of("PLAINS"));
        configuration.set("biomes.search.min-biome-attempts", 1);

        finder(null).findSafeLocationAsync(world, parse(configuration)).join();

        verify(statistics).recordTimeoutFailure();
        verify(statistics, never()).recordBiomeFailure(any());
    }

    @Test
    void onlyPlayerSearchesFailOverToTheCacheAtTheRejectionLimit() {
        candidatesAreInTheWrongBiome();
        LocationFinder finder = finder(null);
        RandomTeleportSettings settings = settings(Map.of(
            "biomes.search.max-biome-rejections", 1,
            "biomes.search.failover-mode", "cache"));

        finder.generateFreshLocationForCache(world, settings).join();
        verify(cache, never()).getRandomCachedLocation(any(), any(), anyBoolean());
        verify(statistics, never()).recordTimeoutFailure();
        verify(statistics, never()).recordBiomeFilterTimeout();

        finder.findSafeLocationAsync(world, settings).join();
        verify(cache, atLeastOnce()).getRandomCachedLocation(any(), any(), anyBoolean());
        verify(statistics).recordTimeoutFailure();
        verify(statistics).recordBiomeFilterTimeout();
    }

    @Test
    void lowMemoryModeSkipsCacheFill() {
        ChunkyWarmupCoordinator coordinator = mock(ChunkyWarmupCoordinator.class);
        when(plugin.getLogger()).thenReturn(Logger.getLogger("test"));
        when(coordinator.hasSufficientMemory()).thenReturn(false);

        assertNull(finder(coordinator).generateFreshLocationForCache(world, settings(Map.of())).join());

        verify(cache, never()).get(any(), any(), any());
    }

    @Test
    void generateSafeLocationForCacheStillUsesAValidCachedSpot() {
        Location cached = new Location(world, 160, 70, 160);
        when(cache.get(any(), any(), any())).thenReturn(cached);
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        LocationFinder finder = finder(null);
        RandomTeleportSettings settings = settings(Map.of());

        when(validator.isSafe(any(), any())).thenReturn(true);
        assertSame(cached, finder.generateSafeLocationForCache(world, settings).join());

        // A cached spot that has become unsafe is replaced by a world search.
        when(validator.isSafe(any(), any())).thenReturn(false);
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(false);
        ChunkLoadQueue queue = mock(ChunkLoadQueue.class);
        when(queue.requestChunkLoad(any(), anyInt(), anyInt()))
            .thenReturn(java.util.concurrent.CompletableFuture.completedFuture(null));
        assertNull(finder.generateSafeLocationForCache(world, settings).join());
    }

    /** Every pick lands on a safe, loaded column whose biome the filter rejects. */
    private void candidatesAreInTheWrongBiome() {
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        Location candidate = mock(Location.class);
        when(candidate.clone()).thenReturn(candidate);
        when(candidate.subtract(0, 1, 0)).thenReturn(candidate);
        when(candidate.getBlock()).thenReturn(mock(Block.class));
        when(worldAccess.getSurfaceY(any(), anyInt(), anyInt())).thenReturn(64);
        when(worldAccess.trySnapshotValidate(any(), anyInt(), anyInt(), anyInt(), anyInt()))
            .thenReturn(candidate);
    }

    private LocationFinder finder(ChunkyWarmupCoordinator coordinator) {
        when(world.getName()).thenReturn("world");
        when(cache.isEnabled()).thenReturn(true);
        ChunkLoadQueue queue = mock(ChunkLoadQueue.class);
        when(queue.isEnabled()).thenReturn(true);
        when(queue.requestChunkLoad(any(), anyInt(), anyInt()))
            .thenReturn(java.util.concurrent.CompletableFuture.completedFuture(null));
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
        when(runtime.worldAccess()).thenReturn(worldAccess);
        return new LocationFinder(plugin, statistics, cache,
            mock(RareBiomeRegistry.class), queue, validator, strategy, runtime, null, coordinator);
    }

    private static YamlConfiguration baseConfiguration() {
        YamlConfiguration configuration = new YamlConfiguration();
        configuration.set("biomes.include", List.of("PLAINS"));
        configuration.set("chunk-loading.only-generated-chunks", true);
        configuration.set("max-attempts", 3);
        return configuration;
    }

    private static RandomTeleportSettings settings(Map<String, Object> overrides) {
        YamlConfiguration configuration = baseConfiguration();
        overrides.forEach(configuration::set);
        return parse(configuration);
    }

    private static RandomTeleportSettings parse(YamlConfiguration configuration) {
        return RandomTeleportSettings.fromConfiguration(configuration, Logger.getLogger("test"));
    }
}
