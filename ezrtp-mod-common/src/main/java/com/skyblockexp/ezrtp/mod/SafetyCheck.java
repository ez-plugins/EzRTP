package com.skyblockexp.ezrtp.mod;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/** Decides whether a player can safely stand at a position. */
public final class SafetyCheck {

    private final Set<String> unsafeBlocks;
    private final boolean rejectLeaves;

    public SafetyCheck(Set<String> unsafeBlocks, boolean rejectLeaves) {
        this.unsafeBlocks = unsafeBlocks;
        this.rejectLeaves = rejectLeaves;
    }

    /**
     * @param feet the block the player's feet would occupy
     */
    public boolean isSafe(BlockGetter level, BlockPos feet) {
        BlockPos floorPos = feet.below();
        BlockState floor = level.getBlockState(floorPos);
        // A sturdy top face rules out air, liquids, plants and other partial blocks.
        if (!floor.isFaceSturdy(level, floorPos, Direction.UP) || isUnsafe(floor)) {
            return false;
        }
        if (rejectLeaves && floor.is(BlockTags.LEAVES)) {
            return false;
        }
        return hasRoom(level, feet) && hasRoom(level, feet.above());
    }

    private boolean hasRoom(BlockGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getCollisionShape(level, pos).isEmpty()
                && state.getFluidState().isEmpty()
                && !isUnsafe(state);
    }

    private boolean isUnsafe(BlockState state) {
        return unsafeBlocks.contains(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
    }
}
