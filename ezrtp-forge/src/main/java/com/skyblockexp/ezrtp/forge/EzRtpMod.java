package com.skyblockexp.ezrtp.forge;

import com.skyblockexp.ezrtp.mod.RtpCommands;
import com.skyblockexp.ezrtp.mod.RtpManager;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;

/** Entry point of EzRTP for Forge. */
@Mod(EzRtpMod.MOD_ID)
public final class EzRtpMod {

    public static final String MOD_ID = "ezrtp";

    public EzRtpMod(FMLJavaModLoadingContext context) {
        RtpManager manager = new RtpManager(FMLPaths.CONFIGDIR.get().resolve("ezrtp.json"));
        RegisterCommandsEvent.BUS.addListener(
                event ->
                        RtpCommands.register(
                                event.getDispatcher(), event.getCommandSelection(), manager));
        ServerStartingEvent.BUS.addListener(event -> manager.reload());
        ServerStoppingEvent.BUS.addListener(event -> manager.clear(event.getServer()));
        TickEvent.ServerTickEvent.Post.BUS.addListener(event -> manager.tick(event.server()));
        if (FMLEnvironment.dist == Dist.CLIENT) {
            EzRtpClient.init();
        }
    }
}
