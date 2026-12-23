package com.skyblockexp.ezrtp.command.subcommands;

import com.skyblockexp.ezrtp.EzRtpPlugin;
import com.skyblockexp.ezrtp.config.EzRtpConfiguration;
import com.skyblockexp.ezrtp.config.RandomTeleportSettings;
import com.skyblockexp.ezrtp.teleport.heatmap.HeatmapSimulationStore;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FakeSubcommandHeightTest {

    @Test
    void simulationWorksWithMaxYButNoMinY() {
        World world = mock(World.class);
        when(world.getName()).thenReturn("world");
        Player player = mock(Player.class);
        when(player.getWorld()).thenReturn(world);
        when(player.hasPermission("ezrtp.heatmap.fake")).thenReturn(true);
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("max-y", 320);
        EzRtpConfiguration configuration = mock(EzRtpConfiguration.class);
        when(configuration.getSettingsForWorld("world"))
                .thenReturn(RandomTeleportSettings.fromConfiguration(yaml, Logger.getLogger("test")));
        HeatmapSimulationStore store = new HeatmapSimulationStore();
        EzRtpPlugin plugin = mock(EzRtpPlugin.class);
        when(plugin.getMessageProvider()).thenReturn(mock(com.skyblockexp.ezrtp.message.MessageProvider.class));
        FakeSubcommand command = new FakeSubcommand(
                plugin, () -> null, () -> configuration, store);

        command.execute(player, new String[] {"5"});

        assertEquals(5, store.getSamples("world").size());
    }
}
