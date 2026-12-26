package com.skyblockexp.ezrtp.teleport.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.skyblockexp.ezrtp.config.RandomTeleportSettings;
import com.skyblockexp.ezrtp.config.network.TeleportQueueSettings;
import com.skyblockexp.ezrtp.message.MessageProvider;
import com.skyblockexp.ezrtp.platform.PlatformScheduler;
import com.skyblockexp.ezrtp.teleport.TeleportReason;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.Test;

class TeleportQueueManagerTest {

    private final List<Runnable> delayed = new ArrayList<>();
    private final Server server = mock(Server.class);

    private TeleportQueueManager manager(int maxSize) {
        JavaPlugin plugin = mock(JavaPlugin.class);
        when(plugin.getServer()).thenReturn(server);
        PlatformScheduler scheduler = mock(PlatformScheduler.class);
        doAnswer(invocation -> {
            delayed.add(invocation.getArgument(0));
            return null;
        }).when(scheduler).executeGlobalDelayed(any(Runnable.class), anyLong());
        TeleportQueueSettings queue = mock(TeleportQueueSettings.class);
        when(queue.isEnabled()).thenReturn(true);
        when(queue.getMaxSize()).thenReturn(maxSize);
        return new TeleportQueueManager(plugin, scheduler, queue, mock(MessageProvider.class));
    }

    private Player player() {
        Player player = mock(Player.class);
        UUID id = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(id);
        when(player.isOnline()).thenReturn(true);
        when(server.getPlayer(id)).thenReturn(player);
        return player;
    }

    private static RandomTeleportSettings silent() {
        RandomTeleportSettings settings = mock(RandomTeleportSettings.class);
        when(settings.isSuppressPlayerMessages()).thenReturn(true);
        return settings;
    }

    @Test
    void queuedTeleportReportsItsResultToTheCaller() {
        TeleportQueueManager manager = manager(10);
        manager.setExecutionHandler((player, settings, reason, callback, completionHook) -> {
            callback.accept(true);
            completionHook.run();
        });
        List<Boolean> results = new ArrayList<>();

        manager.enqueueIfNeeded(player(), silent(), TeleportReason.COMMAND, results::add);
        assertEquals(List.of(), results);
        delayed.remove(0).run();

        assertEquals(List.of(true), results);
    }

    @Test
    void rejectedAndOfflineRequestsReportFailure() {
        TeleportQueueManager manager = manager(1);
        manager.setExecutionHandler((player, settings, reason, callback, completionHook) -> completionHook.run());
        List<Boolean> results = new ArrayList<>();
        Consumer<Boolean> callback = results::add;
        Player queued = player();

        manager.enqueueIfNeeded(queued, silent(), TeleportReason.COMMAND, callback);
        manager.enqueueIfNeeded(player(), silent(), TeleportReason.COMMAND, callback);
        assertEquals(List.of(false), results);

        when(queued.isOnline()).thenReturn(false);
        delayed.remove(0).run();
        assertEquals(List.of(false, false), results);
    }
}
