package com.thenathe.tally.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.tally.golem.SortingBehavior;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.behavior.TransportItemsBetweenContainers;
import net.minecraft.world.entity.animal.golem.CopperGolemAi;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Gives copper golems the index-driven sorting behaviour in the place of the vanilla one. */
@Mixin(CopperGolemAi.class)
abstract class CopperGolemAiMixin {
    // Not required: golems load long after the server has started, and a mod that rewrites this method would otherwise
    // crash it then. Tally says so in the log instead.
    @WrapOperation(
            method = "initIdleActivity",
            require = 0,
            at = @At(value = "NEW", target = "net/minecraft/world/entity/ai/behavior/TransportItemsBetweenContainers"))
    private static TransportItemsBetweenContainers tally$sortFromTheIndex(
            float speedModifier,
            Predicate<BlockState> sourceBlocks,
            Predicate<BlockState> destinationBlocks,
            int horizontalSearchDistance,
            int verticalSearchDistance,
            Map<TransportItemsBetweenContainers.ContainerInteractionState, TransportItemsBetweenContainers.OnTargetReachedInteraction> interactions,
            Consumer<PathfinderMob> onStartTravelling,
            Predicate<TransportItemsBetweenContainers.TransportItemTarget> shouldQueue,
            Operation<TransportItemsBetweenContainers> vanilla) {
        return new SortingBehavior(speedModifier, sourceBlocks, destinationBlocks, horizontalSearchDistance,
                verticalSearchDistance, interactions, onStartTravelling, shouldQueue);
    }
}
