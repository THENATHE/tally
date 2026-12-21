package com.thenathe.tally.golem;

import com.thenathe.tally.storage.StackKey;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

/**
 * Moves items between a container and a stack in hand. Every item taken out of one place is in the returned stack
 * or the other place before the method returns, so nothing can interrupt a move half way.
 */
final class ContainerTransfers {
    private ContainerTransfers() {
    }

    /** Takes up to {@code amount} of one kind of stack, from as many slots as needed. */
    static ItemStack take(Container container, StackKey wanted, int amount) {
        ItemStack taken = ItemStack.EMPTY;
        for (int slot = 0; slot < container.getContainerSize() && taken.getCount() < amount; slot++) {
            if (!wanted.matches(container.getItem(slot))) {
                continue;
            }
            ItemStack part = container.removeItem(slot, amount - taken.getCount());
            if (taken.isEmpty()) {
                taken = part;
            } else {
                taken.grow(part.getCount());
            }
        }
        if (!taken.isEmpty()) {
            container.setChanged();
        }
        return taken;
    }

    /** Puts in as much as fits, topping up stacks before using empty slots, and returns what is left over. */
    static ItemStack put(Container container, ItemStack stack) {
        ItemStack left = stack.copy();
        for (int slot = 0; slot < container.getContainerSize() && !left.isEmpty(); slot++) {
            ItemStack present = container.getItem(slot);
            if (present.isEmpty() || !ItemStack.isSameItemSameComponents(present, left)) {
                continue;
            }
            int moved = Math.min(left.getCount(), container.getMaxStackSize(present) - present.getCount());
            if (moved > 0) {
                container.setItem(slot, present.copyWithCount(present.getCount() + moved));
                left.shrink(moved);
            }
        }
        for (int slot = 0; slot < container.getContainerSize() && !left.isEmpty(); slot++) {
            if (container.getItem(slot).isEmpty() && container.canPlaceItem(slot, left)) {
                container.setItem(slot, left.split(container.getMaxStackSize(left)));
            }
        }
        container.setChanged();
        return left;
    }
}
