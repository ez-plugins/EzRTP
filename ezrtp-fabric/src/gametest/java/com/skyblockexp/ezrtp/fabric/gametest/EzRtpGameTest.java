package com.skyblockexp.ezrtp.fabric.gametest;

import com.mojang.brigadier.CommandDispatcher;
import com.skyblockexp.ezrtp.fabric.EzRtpMod;
import com.skyblockexp.ezrtp.mod.ModConfig;
import com.skyblockexp.ezrtp.mod.RtpCommands;
import com.skyblockexp.ezrtp.mod.RtpManager;
import com.skyblockexp.ezrtp.mod.SafetyCheck;
import java.util.HashSet;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Runs against a real server. All teleport scenarios share one method because the manager and its
 * config are global.
 */
public class EzRtpGameTest {

    @GameTest(maxTicks = 100)
    public void leavesRtpToThePluginOnDedicatedServers(GameTestHelper helper) {
        var dedicated = new CommandDispatcher<CommandSourceStack>();
        RtpCommands.register(dedicated, Commands.CommandSelection.DEDICATED, EzRtpMod.manager());
        helper.assertTrue(dedicated.getRoot().getChild("rtp") == null, "/rtp registered on a server");
        var singleplayer = new CommandDispatcher<CommandSourceStack>();
        RtpCommands.register(
                singleplayer, Commands.CommandSelection.INTEGRATED, EzRtpMod.manager());
        helper.assertTrue(singleplayer.getRoot().getChild("rtp") != null, "/rtp missing");
        helper.succeed();
    }

    @GameTest(maxTicks = 100)
    public void safetyCheck(GameTestHelper helper) {
        SafetyCheck safety =
                new SafetyCheck(new HashSet<>(new ModConfig().unsafeBlocks), true);
        BlockPos floor = new BlockPos(1, 1, 1);
        BlockPos feet = helper.absolutePos(floor.above());

        helper.setBlock(floor, Blocks.STONE);
        helper.assertTrue(safety.isSafe(helper.getLevel(), feet), "stone floor");
        helper.setBlock(floor, Blocks.AIR);
        helper.assertTrue(!safety.isSafe(helper.getLevel(), feet), "air floor");
        helper.setBlock(floor, Blocks.WATER);
        helper.assertTrue(!safety.isSafe(helper.getLevel(), feet), "water floor");
        helper.setBlock(floor, Blocks.MAGMA_BLOCK);
        helper.assertTrue(!safety.isSafe(helper.getLevel(), feet), "magma floor");
        helper.setBlock(floor, Blocks.OAK_LEAVES);
        helper.assertTrue(!safety.isSafe(helper.getLevel(), feet), "leaf floor");
        helper.setBlock(floor, Blocks.STONE);
        helper.setBlock(floor.above(2), Blocks.STONE);
        helper.assertTrue(!safety.isSafe(helper.getLevel(), feet), "blocked head");
        helper.setBlock(floor.above(2), Blocks.AIR);
        helper.setBlock(floor.above(), Blocks.FIRE);
        helper.assertTrue(!safety.isSafe(helper.getLevel(), feet), "standing in fire");
        helper.succeed();
    }

    @GameTest(maxTicks = 70000)
    @SuppressWarnings("removal")
    public void teleport(GameTestHelper helper) {
        RtpManager manager = EzRtpMod.manager();
        ModConfig config = manager.config();
        config.countdownSeconds = 0;
        config.cooldownSeconds = 600;
        // The test server ticks much faster than real time, while chunk generation does not.
        config.searchTimeoutSeconds = 3000;
        for (String dimension : Set.copyOf(config.dimensions.keySet())) {
            config.dimensions.put(dimension, new ModConfig.Area("player", 64, 128));
        }

        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3 start = helper.absoluteVec(new Vec3(1, 2, 1));
        player.teleportTo(start.x, start.y, start.z);
        manager.start(player, null, null);

        helper.startSequence()
                .thenWaitUntil(
                        () -> helper.assertTrue(!manager.isPending(player.getUUID()), "still searching"))
                .thenExecute(
                        () -> {
                            double moved = player.position().distanceTo(start);
                            helper.assertTrue(moved > 60 && moved < 400, "moved " + moved);
                            // A second request is refused while cooling down.
                            manager.start(player, null, null);
                            helper.assertTrue(!manager.isPending(player.getUUID()), "cooldown ignored");
                            manager.back(player);
                            helper.assertTrue(player.position().distanceTo(start) < 1, "not returned");
                            // Moving during the countdown cancels.
                            config.cooldownSeconds = 0;
                            config.countdownSeconds = 5;
                            manager.clearCooldown(player.getUUID());
                            manager.start(player, null, null);
                            player.teleportTo(start.x + 3, start.y, start.z);
                        })
                .thenWaitUntil(
                        () -> helper.assertTrue(!manager.isPending(player.getUUID()), "not cancelled"))
                .thenExecute(
                        () -> {
                            helper.assertTrue(player.position().distanceTo(start) < 4, "moved anyway");
                            // The Nether has a ceiling, so it takes the other search path.
                            config.countdownSeconds = 0;
                            var nether = helper.getLevel().getServer().getLevel(Level.NETHER);
                            helper.assertTrue(nether != null, "no nether");
                            player.teleportTo(nether, 0.5, 70, 0.5, Set.of(), 0, 0, true);
                            manager.start(player, null, null);
                        })
                .thenWaitUntil(
                        () -> helper.assertTrue(!manager.isPending(player.getUUID()), "nether search"))
                .thenExecute(
                        () -> {
                            double moved = Math.hypot(player.getX() - 0.5, player.getZ() - 0.5);
                            helper.assertTrue(moved > 60, "nether: moved " + moved);
                            helper.assertTrue(player.getY() < 125, "on the Nether roof");
                            player.discard();
                        })
                .thenSucceed();
    }
}
