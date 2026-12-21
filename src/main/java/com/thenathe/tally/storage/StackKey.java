package com.thenathe.tally.storage;

import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** An item with its components: two stacks merge exactly when their keys are equal. */
public record StackKey(Item item, DataComponentPatch components) {
    public static StackKey of(ItemStack stack) {
        return new StackKey(stack.getItem(), stack.getComponentsPatch());
    }

    /** The item that signs and chests are matched against. Every decision about where a stack goes asks here. */
    public Item sortingItem() {
        return item;
    }

    public int maxStackSize() {
        return new ItemStack(BuiltInRegistries.ITEM.wrapAsHolder(item), 1, components).getMaxStackSize();
    }

    public boolean matches(ItemStack stack) {
        return stack.is(item) && stack.getComponentsPatch().equals(components);
    }
}
