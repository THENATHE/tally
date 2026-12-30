package com.thenathe.tally.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.thenathe.tally.config.TallyConfig;
import com.thenathe.tally.ledger.Ledger;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The grindstone's two input slots, which otherwise take only what is enchanted or can be damaged. */
@Mixin(targets = {"net.minecraft.world.inventory.GrindstoneMenu$2", "net.minecraft.world.inventory.GrindstoneMenu$3"})
abstract class GrindstoneInputMixin {
    @ModifyReturnValue(method = "mayPlace", at = @At("RETURN"))
    private boolean tally$takeLedgers(boolean accepted, ItemStack stack) {
        return accepted || TallyConfig.get().ledgers && Ledger.is(stack);
    }
}
