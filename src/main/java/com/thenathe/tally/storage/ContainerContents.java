package com.thenathe.tally.storage;

import com.thenathe.tally.ledger.Ledger;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** What one container block held when it was last read. */
final class ContainerContents {
    static final ContainerContents NONE = new ContainerContents();

    /** How many of one kind of stack there are, and how many more fit on top of the stacks already there. */
    record Amount(int count, int roomOnStacks, int maxStackSize) {
        static final Amount NONE = new Amount(0, 0, 0);

        Amount plus(Amount other) {
            return new Amount(count + other.count, roomOnStacks + other.roomOnStacks, maxStackSize);
        }
    }

    final Map<StackKey, Amount> amounts = new LinkedHashMap<>();
    final Set<Item> items = new HashSet<>();
    /**
     * Copper ledgers are what the chest says, not what it holds, and are in neither of the above. So golems have nothing
     * to take where there is only a ledger, and a ledger attracts no other books. That holds while ledgers are switched
     * off as well, so that none is carried away meanwhile.
     */
    final List<Ledger> ledgers = new ArrayList<>();
    int emptySlots;

    static ContainerContents read(Container container) {
        ContainerContents contents = new ContainerContents();
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            ItemStack stack = container.getItem(slot);
            if (stack.isEmpty()) {
                contents.emptySlots++;
                continue;
            }
            if (Ledger.is(stack)) {
                contents.ledgers.add(Ledger.read(stack));
                continue;
            }
            int maxStackSize = container.getMaxStackSize(stack);
            Amount amount = new Amount(stack.getCount(), Math.max(0, maxStackSize - stack.getCount()), maxStackSize);
            StackKey key = StackKey.of(stack);
            contents.amounts.merge(key, amount, Amount::plus);
            contents.items.add(key.sortingItem());
        }
        return contents;
    }
}
