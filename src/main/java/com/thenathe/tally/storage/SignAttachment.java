package com.thenathe.tally.storage;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.CeilingHangingSignBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.WallHangingSignBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Which blocks a sign speaks for. */
public final class SignAttachment {
    private SignAttachment() {
    }

    /**
     * A wall sign belongs to the block behind it, a standing sign to the one below, a sign hanging from a ceiling to
     * the one above. A hanging sign on a wall belongs to the blocks at both ends of its bar.
     */
    public static List<BlockPos> attachedTo(BlockState sign, BlockPos pos) {
        return switch (sign.getBlock()) {
            case WallSignBlock wall -> List.of(pos.relative(sign.getValue(WallSignBlock.FACING).getOpposite()));
            case StandingSignBlock standing -> List.of(pos.below());
            case CeilingHangingSignBlock hanging -> List.of(pos.above());
            case WallHangingSignBlock hanging -> {
                Direction facing = sign.getValue(WallHangingSignBlock.FACING);
                yield List.of(pos.relative(facing.getClockWise()), pos.relative(facing.getCounterClockWise()));
            }
            default -> List.of();
        };
    }
}
