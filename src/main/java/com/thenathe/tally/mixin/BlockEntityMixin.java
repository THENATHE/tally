package com.thenathe.tally.mixin;

import com.thenathe.tally.Tally;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tells the index when a chest, barrel or sign changes. Everything that alters one (players, hoppers, droppers,
 * golems, commands) has to call {@code setChanged()} for the game to save it, so this one hook sees them all.
 */
@Mixin(BlockEntity.class)
abstract class BlockEntityMixin {
    @Shadow
    protected Level level;

    @Inject(method = "setChanged()V", at = @At("TAIL"))
    private void tally$contentsChanged(CallbackInfo callback) {
        if (tally$isIndexed() && level instanceof ServerLevel serverLevel) {
            Tally.updateIndex(serverLevel, index -> index.changed((BlockEntity) (Object) this));
        }
    }

    /** A double chest forming or splitting keeps both block entities; only their block state changes. */
    @Inject(method = "setBlockState", at = @At("TAIL"))
    private void tally$stateChanged(CallbackInfo callback) {
        if (tally$isIndexed() && level instanceof ServerLevel serverLevel) {
            Tally.updateIndex(serverLevel, index -> index.stateChanged((BlockEntity) (Object) this));
        }
    }

    @Unique
    private boolean tally$isIndexed() {
        Object self = this;
        return self instanceof ChestBlockEntity || self instanceof BarrelBlockEntity || self instanceof SignBlockEntity;
    }
}
