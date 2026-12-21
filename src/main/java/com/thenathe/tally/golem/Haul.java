package com.thenathe.tally.golem;

import com.thenathe.tally.storage.StackKey;
import net.minecraft.core.BlockPos;

/**
 * One trip a golem has decided on.
 *
 * @param source      the copper chest to take from, or null when the golem already has the items in hand
 * @param destination where the items go
 * @param returning   true when nothing can take the items any more and they go back into a copper chest
 */
record Haul(BlockPos source, StackKey stack, int amount, BlockPos destination, boolean returning) {
    boolean isPickup() {
        return source != null;
    }

    /** The chest the golem walks to next. */
    BlockPos nextStop() {
        return isPickup() ? source : destination;
    }
}
