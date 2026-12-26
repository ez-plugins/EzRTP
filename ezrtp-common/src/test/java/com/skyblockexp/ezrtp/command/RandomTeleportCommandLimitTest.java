package com.skyblockexp.ezrtp.command;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skyblockexp.ezrtp.EzRtpPlugin;
import com.skyblockexp.ezrtp.config.EzRtpConfiguration;
import com.skyblockexp.ezrtp.config.NamedCenter;
import com.skyblockexp.ezrtp.config.RandomTeleportSettings;
import com.skyblockexp.ezrtp.config.teleport.RtpLimitSettings;
import com.skyblockexp.ezrtp.gui.RandomTeleportGuiManager;
import com.skyblockexp.ezrtp.message.MessageKey;
import com.skyblockexp.ezrtp.message.MessageProvider;
import com.skyblockexp.ezrtp.storage.RtpUsageStorage;
import com.skyblockexp.ezrtp.teleport.RandomTeleportService;
import com.skyblockexp.ezrtp.teleport.TeleportReason;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Logger;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

class RandomTeleportCommandLimitTest {

    private final RandomTeleportService service = mock(RandomTeleportService.class);
    private final RtpUsageStorage usage = mock(RtpUsageStorage.class);
    private final EzRtpConfiguration configuration = mock(EzRtpConfiguration.class);
    private final Player player = mock(Player.class);

    /** A player on cooldown, on a server whose menu is disabled. */
    private RandomTeleportCommand command() {
        EzRtpPlugin plugin = mock(EzRtpPlugin.class);
        MessageProvider messages = mock(MessageProvider.class);
        when(messages.getMessage(MessageKey.COOLDOWN)).thenReturn("wait <seconds> seconds");
        when(plugin.getMessageProvider()).thenReturn(messages);
        when(plugin.getConfig()).thenReturn(new org.bukkit.configuration.file.YamlConfiguration());
        World world = mock(World.class);
        when(world.getName()).thenReturn("world");
        UUID id = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(id);
        when(player.getWorld()).thenReturn(world);

        RtpLimitSettings limit = mock(RtpLimitSettings.class);
        when(limit.getCooldownSeconds()).thenReturn(300);
        when(usage.getLastRtpTime(id, "world")).thenReturn(System.currentTimeMillis());
        RandomTeleportSettings settings = RandomTeleportSettings.fromConfiguration(
                new MemoryConfiguration(), Logger.getAnonymousLogger());
        when(configuration.getDefaultSettings()).thenReturn(settings);
        when(configuration.getSettingsForWorld("world")).thenReturn(settings);
        when(configuration.getNamedCenter("spawn"))
                .thenReturn(Optional.of(new NamedCenter("spawn", "world", 0, 0)));
        when(configuration.getBypassPermissions()).thenReturn(List.of());
        when(configuration.getLimitSettings("world", null)).thenReturn(limit);
        when(configuration.isAllowGuiDuringCooldown()).thenReturn(true);

        return new RandomTeleportCommand(plugin, () -> service, () -> configuration, () -> null,
                mock(RandomTeleportGuiManager.class), null, usage, null, null, null);
    }

    private void run(String... args) {
        command().onCommand(player, mock(Command.class), "rtp", args);
    }

    private void verifyNoTeleport() {
        verify(service, never()).teleportPlayer(any(Player.class), any(RandomTeleportSettings.class),
                any(TeleportReason.class), any());
        verify(service, never()).teleportPlayer(any(Player.class), any(RandomTeleportSettings.class),
                any(TeleportReason.class));
    }

    @Test
    void cooldownAppliesWhenTheMenuDoesNotOpen() {
        run();

        verifyNoTeleport();
    }

    @Test
    void standingInAnotherWorldDoesNotSkipTheCooldown() {
        RandomTeleportCommand command = command();
        World nether = mock(World.class);
        when(nether.getName()).thenReturn("world_nether");
        when(player.getWorld()).thenReturn(nether);

        command.onCommand(player, mock(Command.class), "rtp", new String[0]);

        verifyNoTeleport();
    }

    @Test
    void cooldownAppliesToNamedCenters() {
        run("spawn");

        verifyNoTeleport();
    }
}
