package com.skyblockexp.ezrtp.fabric;

import com.skyblockexp.ezrtp.mod.RtpCommands;
import com.skyblockexp.ezrtp.mod.RtpManager;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;

/** Entry point of EzRTP for Fabric. */
public final class EzRtpMod implements ModInitializer {

    public static final String MOD_ID = "ezrtp";

    private static final RtpManager MANAGER =
            new RtpManager(FabricLoader.getInstance().getConfigDir().resolve("ezrtp.json"));

    public static RtpManager manager() {
        return MANAGER;
    }

    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register(
                (dispatcher, buildContext, selection) ->
                        RtpCommands.register(dispatcher, selection, MANAGER));
        ServerLifecycleEvents.SERVER_STARTING.register(server -> MANAGER.reload());
        ServerLifecycleEvents.SERVER_STOPPING.register(MANAGER::clear);
        ServerTickEvents.END_SERVER_TICK.register(MANAGER::tick);
    }
}
