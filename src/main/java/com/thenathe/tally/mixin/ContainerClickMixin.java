package com.thenathe.tally.mixin;

import com.thenathe.tally.Faults;
import com.thenathe.tally.ledger.LedgerClicks;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Lets ledgers have the clicks meant for them. The priority puts this behind the same hook of any mod with an ordinary
 * one, Vanilla+ Features above all: what that takes for itself never gets here.
 */
@Mixin(value = AbstractContainerMenu.class, priority = 1500)
abstract class ContainerClickMixin {
    @Inject(method = "clicked", at = @At("HEAD"), cancellable = true)
    private void tally$takeClickForLedger(int slotIndex, int button, ContainerInput input, Player player, CallbackInfo callback) {
        if (player instanceof ServerPlayer serverPlayer) {
            try {
                if (LedgerClicks.take((AbstractContainerMenu) (Object) this, slotIndex, button, input, serverPlayer)) {
                    callback.cancel();
                }
            } catch (RuntimeException fault) {
                Faults.report("looking at a click for ledgers", fault);
            }
        }
    }
}
