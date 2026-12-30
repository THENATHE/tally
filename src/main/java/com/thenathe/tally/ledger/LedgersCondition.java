package com.thenathe.tally.ledger;

import com.mojang.serialization.MapCodec;
import com.thenathe.tally.Tally;
import com.thenathe.tally.config.TallyConfig;
import net.fabricmc.fabric.api.resource.conditions.v1.ResourceCondition;
import net.fabricmc.fabric.api.resource.conditions.v1.ResourceConditionType;
import net.fabricmc.fabric.api.resource.conditions.v1.ResourceConditions;
import net.minecraft.core.HolderGetter;

/** Leaves the recipes out of the data pack while ledgers are switched off: {@code {"condition": "tally:ledgers"}}. */
public record LedgersCondition() implements ResourceCondition {
    private static final ResourceConditionType<LedgersCondition> TYPE =
            ResourceConditionType.create(Tally.id("ledgers"), MapCodec.unit(new LedgersCondition()));

    public static void register() {
        ResourceConditions.register(TYPE);
    }

    @Override
    public ResourceConditionType<?> getType() {
        return TYPE;
    }

    @Override
    public boolean test(HolderGetter.Provider registries) {
        return TallyConfig.get().ledgers;
    }
}
