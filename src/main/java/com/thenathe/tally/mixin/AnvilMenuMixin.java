package com.thenathe.tally.mixin;

import com.thenathe.tally.ledger.Ledger;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * An anvil only renames a ledger. To the game it is an enchanted book, which takes up the enchantments of another one
 * and can be the book that is used up for a rename of something else. Neither has a purpose for a ledger, so with one in
 * either slot and anything in the second there is no result.
 */
@Mixin(AnvilMenu.class)
abstract class AnvilMenuMixin {
    @Shadow
    @Final
    private DataSlot cost;

    @Inject(method = "createResult", at = @At("RETURN"))
    private void tally$onlyRenameLedgers(CallbackInfo callback) {
        AbstractContainerMenu anvil = (AbstractContainerMenu) (Object) this;
        ItemStack first = anvil.getSlot(AnvilMenu.INPUT_SLOT).getItem();
        ItemStack second = anvil.getSlot(AnvilMenu.ADDITIONAL_SLOT).getItem();
        if (!second.isEmpty() && (Ledger.is(first) || Ledger.is(second))) {
            anvil.getSlot(AnvilMenu.RESULT_SLOT).set(ItemStack.EMPTY);
            cost.set(0);
        }
    }
}
