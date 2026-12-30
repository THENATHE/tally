package com.thenathe.tally.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.thenathe.tally.ledger.Ledger;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A ledger alone in the grindstone comes out with an empty list. */
@Mixin(GrindstoneMenu.class)
abstract class GrindstoneMenuMixin {
    @ModifyReturnValue(method = "computeResult", at = @At("RETURN"))
    private ItemStack tally$clearLedger(ItemStack result, ItemStack input, ItemStack additional) {
        if (input.isEmpty() == additional.isEmpty()) {
            return result;
        }
        ItemStack only = input.isEmpty() ? additional : input;
        // The game gives nothing for a stack of several either, and taking the result empties the slot whatever it held.
        return Ledger.is(only) && only.getCount() == 1 ? Ledger.cleared(only) : result;
    }
}
