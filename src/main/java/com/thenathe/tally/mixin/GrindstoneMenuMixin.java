package com.thenathe.tally.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.thenathe.tally.config.TallyConfig;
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
        if (!Ledger.is(only)) {
            return result;
        }
        // The game's own result for an enchanted one would be a plain book that still carries the mark, so a ledger
        // gets either Tally's result or none: none while ledgers are switched off, and none for a stack of several,
        // which the game refuses too and where taking the result would empty the slot whatever it held.
        return TallyConfig.get().ledgers && only.getCount() == 1 ? Ledger.cleared(only) : ItemStack.EMPTY;
    }
}
