package com.skyblockexp.ezrtp.teleport;

import com.skyblockexp.ezrtp.config.RandomTeleportSettings;
import com.skyblockexp.ezrtp.message.MessageProvider;
import com.skyblockexp.ezrtp.platform.PlatformScheduler;
import com.skyblockexp.ezrtp.statistics.RtpStatistics;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TeleportResultHandlerHistoryTest {

    @Test
    void successfulTeleportIsRecordedForTheHeatmapWithoutBiomeFilters() {
        World world = mock(World.class);
        when(world.getName()).thenReturn("world");
        RandomTeleportSettings settings = mock(RandomTeleportSettings.class);
        when(settings.isSuppressPlayerMessages()).thenReturn(true);
        LocationFinder locationFinder = mock(LocationFinder.class);
        TeleportResultHandler handler = new TeleportResultHandler(
                mock(org.bukkit.plugin.java.JavaPlugin.class),
                mock(PlatformScheduler.class),
                mock(MessageProvider.class),
                mock(RtpStatistics.class),
                locationFinder);

        Location destination = new Location(world, 800, 64, -900);
        handler.handleSuccess(mock(Player.class), destination, null, settings,
                0L, null, false, true, destination);

        assertEquals(800, handler.getTeleportHistory().getSamples("world").get(0).getBlockX());
        // A used destination must not be offered to the next request.
        verify(locationFinder, never()).cacheValidLocation(any(), any());
    }

    @Test
    void emptyCacheFallbackRefillsWithAFreshSearch() {
        World world = mock(World.class);
        RandomTeleportSettings settings = mock(RandomTeleportSettings.class, RETURNS_DEEP_STUBS);
        when(settings.isSuppressPlayerMessages()).thenReturn(true);
        when(settings.getWorldName()).thenReturn("world");
        when(settings.getPreCacheSettings().isEnabled()).thenReturn(true);
        when(settings.isBiomeFilteringEnabled()).thenReturn(true);
        when(settings.isBiomeSystemEnabled()).thenReturn(true);
        when(settings.getBiomeInclude()).thenReturn(java.util.Set.of(org.bukkit.block.Biome.PLAINS));
        LocationFinder locationFinder = mock(LocationFinder.class);
        Location fresh = new Location(world, 1, 64, 1);
        when(locationFinder.generateFreshLocationForCache(world, settings))
                .thenReturn(java.util.concurrent.CompletableFuture.completedFuture(fresh));
        TeleportResultHandler handler = new TeleportResultHandler(
                mock(org.bukkit.plugin.java.JavaPlugin.class),
                mock(PlatformScheduler.class),
                mock(MessageProvider.class),
                mock(RtpStatistics.class),
                locationFinder);

        try (var bukkit = mockStatic(org.bukkit.Bukkit.class)) {
            bukkit.when(() -> org.bukkit.Bukkit.getWorld("world")).thenReturn(world);
            handler.handleFailure(mock(Player.class), settings,
                    new SearchResult(java.util.Optional.empty(), false, false, true, false, true,
                            SearchResult.SearchLimitType.NONE),
                    0L, null, false, true);
        }

        verify(locationFinder).cacheValidLocation(fresh, settings);
    }
}
