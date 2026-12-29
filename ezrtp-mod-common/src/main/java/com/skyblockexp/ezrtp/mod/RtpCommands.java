package com.skyblockexp.ezrtp.mod;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.ResourceOrTagArgument;
import net.minecraft.core.registries.Registries;

/** {@code /rtp}. No permission level is required, so it works with cheats turned off. */
public final class RtpCommands {

    private RtpCommands() {}

    /**
     * Registers {@code /rtp} for singleplayer and LAN. A dedicated server is left alone, so the
     * EzRTP plugin's command is the one that runs there.
     */
    public static void register(
            CommandDispatcher<CommandSourceStack> dispatcher,
            Commands.CommandSelection selection,
            RtpManager manager) {
        if (selection == Commands.CommandSelection.DEDICATED) {
            return;
        }
        dispatcher.register(
                Commands.literal("rtp")
                        .executes(
                                context -> {
                                    manager.start(context.getSource().getPlayerOrException(), null, null);
                                    return 1;
                                })
                        .then(
                                Commands.literal("back")
                                        .executes(
                                                context -> {
                                                    manager.back(context.getSource().getPlayerOrException());
                                                    return 1;
                                                }))
                        .then(
                                Commands.literal("cancel")
                                        .executes(
                                                context -> {
                                                    manager.cancel(context.getSource().getPlayerOrException());
                                                    return 1;
                                                }))
                        .then(
                                Commands.literal("reload")
                                        .executes(
                                                context -> {
                                                    boolean loaded = manager.reload();
                                                    context
                                                            .getSource()
                                                            .sendSystemMessage(
                                                                    Messages.chat(loaded ? "reloaded" : "reload_failed"));
                                                    return loaded ? 1 : 0;
                                                }))
                        .then(
                                Commands.literal("biome")
                                        .then(
                                                Commands.argument(
                                                                "biome", ResourceOrTagArgument.resourceOrTag(Registries.BIOME))
                                                        .executes(
                                                                context -> {
                                                                    var biome =
                                                                            ResourceOrTagArgument.getResourceOrTag(
                                                                                    context, "biome", Registries.BIOME);
                                                                    manager.start(
                                                                            context.getSource().getPlayerOrException(),
                                                                            biome,
                                                                            biome.asPrintable());
                                                                    return 1;
                                                                }))));
    }
}
