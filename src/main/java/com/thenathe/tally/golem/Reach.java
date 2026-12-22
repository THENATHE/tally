package com.thenathe.tally.golem;

import com.thenathe.tally.config.TallyConfig;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Where a golem has to stand to use a chest. */
final class Reach {
    /** A floor this thin, such as a slab, is something to stand on inside its own block. */
    private static final double LOW_FLOOR = 0.51;
    private static final double RIDING_DISTANCE = 1.0;

    private Reach() {
    }

    /**
     * The blocks next to a chest from which it can be used: straight in front of any side, with nothing solid between
     * the golem and the chest above it, down to {@code reachHeight} chests below, or one block up for chests set
     * into the floor. Whether there is a floor to stand on is left to the pathfinder.
     */
    static Set<BlockPos> standingBlocks(Level level, List<BlockPos> chest) {
        Set<BlockPos> blocks = new HashSet<>();
        for (BlockPos block : chest) {
            boolean openAbove = isPassable(level, block.above());
            if (openAbove) {
                blocks.add(block.above());
            }
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos beside = block.relative(direction);
                if (chest.contains(beside) || !level.isLoaded(beside)) {
                    continue;
                }
                if (openAbove && isPassable(level, beside.above())) {
                    blocks.add(beside.above());
                }
                addColumn(level, beside, blocks);
            }
        }
        return blocks;
    }

    private static void addColumn(Level level, BlockPos top, Set<BlockPos> blocks) {
        for (int depth = 0; depth < TallyConfig.get().reachHeight; depth++) {
            BlockPos block = top.below(depth);
            VoxelShape shape = level.getBlockState(block).getCollisionShape(level, block);
            if (shape.isEmpty()) {
                blocks.add(block);
                continue;
            }
            if (shape.max(Direction.Axis.Y) <= LOW_FLOOR) {
                blocks.add(block);
            }
            return;
        }
    }

    private static boolean isPassable(Level level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    static boolean isStandingAt(PathfinderMob golem, BlockPos standing) {
        Vec3 position = golem.position();
        return Math.abs(position.x - (standing.getX() + 0.5)) <= 0.6
                && Math.abs(position.z - (standing.getZ() + 0.5)) <= 0.6
                && Math.abs(position.y - standing.getY()) < 1.0;
    }

    /** A riding golem can't walk; it uses what its minecart or boat brings it next to. */
    static boolean isBesideRider(PathfinderMob golem, List<BlockPos> chest) {
        AABB body = golem.getBoundingBox();
        for (BlockPos block : chest) {
            AABB reachable = new AABB(block).inflate(RIDING_DISTANCE, 0, RIDING_DISTANCE)
                    .expandTowards(0, 1 - TallyConfig.get().reachHeight, 0);
            if (reachable.intersects(body)) {
                return true;
            }
        }
        return false;
    }
}
