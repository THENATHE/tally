package com.thenathe.tally.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.thenathe.tally.Faults;
import com.thenathe.tally.sign.SignColors;
import com.thenathe.tally.sign.SignFeedback;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.FilteredText;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SignBlockEntity.class)
abstract class SignBlockEntityMixin {
    /** Colours rule lines in what players are sent. The sign itself, and so the save, keeps the player's own text. */
    @ModifyReturnValue(method = "getUpdateTag", at = @At("RETURN"))
    private CompoundTag tally$colorRuleLines(CompoundTag tag) {
        SignBlockEntity sign = (SignBlockEntity) (Object) this;
        return sign.getLevel() instanceof ServerLevel level ? SignColors.apply(level, sign, tag) : tag;
    }

    /** Runs once the text of an edited sign is in place, also after a chat filter has looked at it. */
    @Inject(method = "updateSignText", at = @At("TAIL"))
    private void tally$tellWhatWasUnderstood(Player player, SignTextSlot side, List<FilteredText> lines, CallbackInfo callback) {
        SignBlockEntity sign = (SignBlockEntity) (Object) this;
        if (player instanceof ServerPlayer serverPlayer && sign.getLevel() instanceof ServerLevel level) {
            try {
                SignFeedback.afterEditing(level, sign, serverPlayer);
            } catch (RuntimeException fault) {
                Faults.report("reading the sign at " + sign.getBlockPos().toShortString(), fault);
            }
        }
    }
}
