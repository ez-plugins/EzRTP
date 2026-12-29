package com.skyblockexp.ezrtp.fabric.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.skyblockexp.ezrtp.fabric.EzRtpMod;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

/** Adds a key for {@code /rtp}. It is unbound so it cannot clash with other mods. */
public final class EzRtpClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category =
                KeyMapping.Category.register(Identifier.fromNamespaceAndPath(EzRtpMod.MOD_ID, "main"));
        KeyMapping key =
                KeyMappingHelper.registerKeyMapping(
                        new KeyMapping("key.ezrtp.rtp", InputConstants.UNKNOWN.getValue(), category));
        ClientTickEvents.END_CLIENT_TICK.register(
                client -> {
                    while (key.consumeClick()) {
                        if (client.player != null) {
                            client.player.connection.sendCommand("rtp");
                        }
                    }
                });
    }
}
