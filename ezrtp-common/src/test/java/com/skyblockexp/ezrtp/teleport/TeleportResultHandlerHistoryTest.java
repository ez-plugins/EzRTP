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
import static org.mockito.Mockito.mock;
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
}
