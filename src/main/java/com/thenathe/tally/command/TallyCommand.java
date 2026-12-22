package com.thenathe.tally.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.thenathe.tally.Tally;
import com.thenathe.tally.config.TallyConfig;
import com.thenathe.tally.rules.ChestRule;
import com.thenathe.tally.rules.LineStatus;
import com.thenathe.tally.sign.RuleSummary;
import com.thenathe.tally.storage.Storage;
import com.thenathe.tally.storage.StorageIndex;
import java.util.List;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** {@code /tally reload} and {@code /tally info}, for operators. */
public final class TallyCommand {
    private static final double LOOK_DISTANCE = 8.0;
    private static final int NAMES_SHOWN = 12;

    private TallyCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("tally")
                .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .then(Commands.literal("reload").executes(context -> reload(context.getSource())))
                .then(Commands.literal("info").executes(context -> info(context.getSource()))));
    }

    private static int reload(CommandSourceStack source) {
        if (!Tally.reload(source.getServer())) {
            source.sendFailure(Component.literal("Couldn't read config/tally.json, so the old settings stay. The server log says why."));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Tally's settings and aliases were read again."), true);
        return Command.SINGLE_SUCCESS;
    }

    private static int info(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        StorageIndex index = Tally.index(player.level());
        StorageIndex.Statistics numbers = index.statistics();
        source.sendSuccess(() -> Component.literal("Index: " + numbers.containers() + " chests and barrels and " + numbers.signs()
                + " signs in " + numbers.chunks() + " chunks; " + numbers.claims() + " trips under way; "
                + numbers.plans() + " plans and " + numbers.refreshes() + " chest readings since start."), false);

        HitResult hit = player.pick(LOOK_DISTANCE, 1.0F, false);
        Storage storage = hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK ? index.at(block.getBlockPos()) : null;
        if (!TallyConfig.get().enabled) {
            source.sendSuccess(() -> Component.literal("Tally is switched off in config/tally.json, so golems behave as in the unmodded game."), false);
        }
        if (storage == null) {
            boolean lookingAtChest = hit instanceof BlockHitResult block && index.isKnown(block.getBlockPos());
            source.sendSuccess(() -> Component.literal(lookingAtChest
                    ? "Golems leave this chest alone: it is locked, holds loot nobody has looked at yet, or is at the edge of the loaded area."
                    : "Look at a chest or barrel, not its sign, to see what golems make of it."), false);
            return Command.SINGLE_SUCCESS;
        }
        source.sendSuccess(() -> describe(storage), false);
        source.sendSuccess(() -> Component.literal(count(storage.stacks().size(), "kind") + " of items inside, "
                + count(storage.emptySlots(), "empty slot") + ", " + count(golemsInRange(player, storage), "golem") + " in range."), false);
        return Command.SINGLE_SUCCESS;
    }

    private static String count(int number, String what) {
        return number + " " + what + (number == 1 ? "" : "s");
    }

    private static Component describe(Storage storage) {
        if (storage.isSource()) {
            return Component.literal("A copper chest: golems take from it whatever has a place to go.");
        }
        if (!storage.isDestination()) {
            return Component.literal("A barrel: golems leave all of them alone, as \"barrels\" is NONE in config/tally.json.");
        }
        ChestRule<Item> rule = storage.rule();
        if (rule == null) {
            return Component.literal(storage.isBarrel() && TallyConfig.get().barrels != TallyConfig.Barrels.ALL
                    ? "A barrel without a rule sign: golems leave it alone."
                    : "No rule: takes items it already holds, or anything while it's empty.");
        }
        MutableComponent text = Component.literal(rule.isDump() ? "A dump, accepts: " : "Accepts " + rule.accepted().size() + " items: ").append(RuleSummary.describe(rule, NAMES_SHOWN));
        List<LineStatus> statuses = rule.statuses();
        for (int line = 0; line < statuses.size(); line++) {
            if (statuses.get(line) == LineStatus.NOT_UNDERSTOOD) {
                text.append(Component.literal("\nNot understood: \"" + rule.lines().get(line) + "\""));
            }
        }
        return text;
    }

    private static int golemsInRange(ServerPlayer player, Storage storage) {
        TallyConfig config = TallyConfig.get();
        AABB area = new AABB(storage.pos()).inflate(config.searchRadius, config.verticalSearchRadius, config.searchRadius);
        return player.level().getEntitiesOfClass(CopperGolem.class, area).size();
    }
}
