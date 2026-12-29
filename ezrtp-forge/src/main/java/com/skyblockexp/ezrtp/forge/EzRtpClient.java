package com.skyblockexp.ezrtp.forge;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;

/** Adds a key for {@code /rtp}. It is unbound so it cannot clash with other mods. */
final class EzRtpClient {

    private EzRtpClient() {}

    static void init() {
        KeyMapping.Category category =
                KeyMapping.Category.register(
                        Identifier.fromNamespaceAndPath(EzRtpMod.MOD_ID, "main"));
        KeyMapping key =
                new KeyMapping("key.ezrtp.rtp", InputConstants.UNKNOWN.getValue(), category);
        RegisterKeyMappingsEvent.BUS.addListener(event -> event.register(key));
        TickEvent.ClientTickEvent.Post.BUS.addListener(
                event -> {
                    while (key.consumeClick()) {
                        var player = Minecraft.getInstance().player;
                        if (player != null) {
                            // On a server this reaches the plugin's /rtp.
                            player.connection.sendCommand("rtp");
                        }
                    }
                });
    }
}
