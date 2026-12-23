package com.skyblockexp.ezrtp.command.subcommands;

import com.skyblockexp.ezrtp.EzRtpPlugin;
import com.skyblockexp.ezrtp.teleport.heatmap.HeatmapSimulationStore;
import com.skyblockexp.teamsapi.api.TeamsAPI;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

class FakeSubcommandTeamsApiTest {

    @Test
    void claimSimulationLeavesTeamsApiAloneWhenItIsNotInstalled() {
        EzRtpPlugin plugin = mock(EzRtpPlugin.class, RETURNS_DEEP_STUBS);
        when(plugin.getServer().getPluginManager().isPluginEnabled("TeamsAPI")).thenReturn(false);
        Player player = mock(Player.class);
        when(player.hasPermission("ezrtp.heatmap.fake")).thenReturn(true);
        FakeSubcommand command = new FakeSubcommand(plugin, () -> null, () -> null, new HeatmapSimulationStore());

        try (MockedStatic<TeamsAPI> teams = mockStatic(TeamsAPI.class)) {
            command.execute(player, new String[] {"10", "claims"});

            teams.verifyNoInteractions();
        }
    }
}
