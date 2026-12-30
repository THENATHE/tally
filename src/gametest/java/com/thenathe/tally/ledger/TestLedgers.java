package com.thenathe.tally.ledger;

import java.util.Arrays;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Ledgers that are already written. */
public final class TestLedgers {
    private TestLedgers() {
    }

    public static ItemStack listing(Item... items) {
        return listing(Arrays.stream(items).map(Ledger::idOf).toList());
    }

    public static ItemStack listing(List<String> ids) {
        ItemStack ledger = Ledger.blank();
        Ledger.write(ledger, ids);
        return ledger;
    }

    public static ItemStack named(String name, Item... items) {
        ItemStack ledger = listing(items);
        ledger.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        return ledger;
    }
}
