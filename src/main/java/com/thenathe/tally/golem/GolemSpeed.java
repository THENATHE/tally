package com.thenathe.tally.golem;

import com.thenathe.tally.Tally;
import com.thenathe.tally.config.TallyConfig;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.golem.CopperGolem;

/**
 * The configured walking speed, as a transient attribute modifier. The game never saves those, so golems are back to
 * their own speed as soon as the mod is gone.
 */
public final class GolemSpeed {
    private static final Identifier MODIFIER = Tally.id("speed");

    private GolemSpeed() {
    }

    /** For an entity that just loaded; anything but a copper golem is left alone. */
    public static void apply(Entity entity) {
        AttributeInstance speed = entity instanceof CopperGolem golem ? golem.getAttribute(Attributes.MOVEMENT_SPEED) : null;
        if (speed == null) {
            return;
        }
        TallyConfig config = TallyConfig.get();
        if (config.enabled && config.speedMultiplier != 1.0) {
            // Mobs use this attribute as their speed and again as their forward input, so ground covered goes with its square.
            double factor = Math.sqrt(config.speedMultiplier);
            speed.addOrUpdateTransientModifier(new AttributeModifier(MODIFIER, factor - 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        } else {
            speed.removeModifier(MODIFIER);
        }
    }

    public static void applyToAll(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            level.getEntities(EntityTypes.COPPER_GOLEM, golem -> true).forEach(GolemSpeed::apply);
        }
    }
}
