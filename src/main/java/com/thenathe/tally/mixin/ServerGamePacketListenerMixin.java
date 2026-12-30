package com.thenathe.tally.mixin;

import com.thenathe.tally.Faults;
import com.thenathe.tally.ledger.LedgerClicks;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ServerGamePacketListenerImpl.class, priority = 1500)
abstract class ServerGamePacketListenerMixin {
    @Shadow
    public ServerPlayer player;

    @Inject(method = "handleContainerClick", at = @At("RETURN"))
    private void tally$openLedgerAfterClick(ServerboundContainerClickPacket packet, CallbackInfo callback) {
        try {
            LedgerClicks.openPending(player);
        } catch (RuntimeException fault) {
            Faults.report("opening a ledger", fault);
        }
    }
}
