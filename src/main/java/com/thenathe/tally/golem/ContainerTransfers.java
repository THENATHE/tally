package com.thenathe.tally.golem;

import com.thenathe.tally.storage.StackKey;
import java.util.function.Consumer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

/**
 * Moves items between a container and a golem's hand. Each step takes items off one side and adds the same number to
 * the other, in an order that keeps the count right even if whatever listens to the container throws an exception.
 */
final class ContainerTransfers {
    private ContainerTransfers() {
    }

    /** Takes up to {@code amount} of one kind of stack, from as many slots as needed, and puts them in the hand. */
    static void take(Container container, StackKey wanted, int amount, Consumer<ItemStack> hand) {
        ItemStack taken = ItemStack.EMPTY;
        try {
            for (int slot = 0; slot < container.getContainerSize() && taken.getCount() < amount; slot++) {
                ItemStack present = container.getItem(slot);
                if (!wanted.matches(present)) {
                    continue;
                }
                int moved = Math.min(present.getCount(), amount - taken.getCount());
                taken = present.copyWithCount(taken.getCount() + moved);
                container.removeItem(slot, moved);
            }
        } finally {
            hand.accept(taken);
        }
        if (!taken.isEmpty()) {
            container.setChanged();
        }
    }

    /** Puts in as much as fits, topping up stacks before using empty slots; {@code left} is what remains in the hand. */
    static void put(Container container, ItemStack left) {
        for (int slot = 0; slot < container.getContainerSize() && !left.isEmpty(); slot++) {
            ItemStack present = container.getItem(slot);
            if (present.isEmpty() || !ItemStack.isSameItemSameComponents(present, left)) {
                continue;
            }
            int moved = Math.min(left.getCount(), container.getMaxStackSize(present) - present.getCount());
            if (moved > 0) {
                left.shrink(moved);
                container.setItem(slot, present.copyWithCount(present.getCount() + moved));
            }
        }
        for (int slot = 0; slot < container.getContainerSize() && !left.isEmpty(); slot++) {
            if (container.getItem(slot).isEmpty() && container.canPlaceItem(slot, left)) {
                container.setItem(slot, left.split(container.getMaxStackSize(left)));
            }
        }
        container.setChanged();
    }
}
