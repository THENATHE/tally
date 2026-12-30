package com.thenathe.tally.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.thenathe.tally.Tally;
import com.thenathe.tally.config.TallyConfig;
import com.thenathe.tally.ledger.Ledger;
import com.thenathe.tally.ledger.LedgerText;
import com.thenathe.tally.rules.ChestRule;
import com.thenathe.tally.rules.Groups;
import com.thenathe.tally.rules.LineStatus;
import com.thenathe.tally.rules.RuleCompiler;
import com.thenathe.tally.sign.RuleSummary;
import com.thenathe.tally.storage.Storage;
import com.thenathe.tally.storage.StorageIndex;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** {@code /tally reload}, {@code /tally info} and {@code /tally groups}, for operators. */
public final class TallyCommand {
    private static final double LOOK_DISTANCE = 8.0;
    private static final int NAMES_SHOWN = 12;
    private static final int GROUP_ITEMS_SHOWN = 40;
    private static final String FARM = " farm";

    private TallyCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("tally")
                .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .then(Commands.literal("reload").executes(context -> reload(context.getSource())))
                .then(Commands.literal("info").executes(context -> info(context.getSource())))
                .then(Commands.literal("groups").executes(context -> groups(context.getSource()))
                        .then(Commands.argument("name", StringArgument.greedyString())
                                .suggests(SuggestionProviders.serverOnly((server, context, builder) -> SuggestionContext.suggest(allGroupNames(), builder)))
                                .executes(context -> group(context.getSource(), StringArgument.getString(context, "name"))))));
    }

    private static List<String> allGroupNames() {
        RuleCompiler<Item> rules = Tally.rules().compiler();
        List<String> names = new ArrayList<>(rules.ownGroupNames());
        rules.groupNames().values().forEach(names::addAll);
        return names.stream().map(TallyCommand::written).toList();
    }

    private static int groups(CommandSourceStack source) {
        RuleCompiler<Item> rules = Tally.rules().compiler();
        MutableComponent text = Component.literal("Groups for signs, written with a #. Two make a new one: #iron_tools. /tally groups <name> shows what is in one.");
        rules.groupNames().forEach((heading, names) -> appendNames(text, heading, names));
        if (!rules.ownGroupNames().isEmpty()) {
            appendNames(text, "This server's own", rules.ownGroupNames());
        }
        source.sendSuccess(() -> text, false);
        return Command.SINGLE_SUCCESS;
    }

    private static void appendNames(MutableComponent text, String heading, Collection<String> names) {
        if (names.stream().allMatch(name -> name.endsWith(FARM))) {
            // Eighty times the same word would only hide the names.
            appendNames(text, heading + ", such as #" + written(names.iterator().next()), names.stream().map(name -> name.replace(FARM, "")).toList());
            return;
        }
        text.append(Component.literal("\n" + heading + ": ").withStyle(ChatFormatting.GOLD))
                .append(names.stream().map(TallyCommand::written).collect(Collectors.joining(", ")));
    }

    /** Spaces work as well, but underscores show where one name ends and the next begins. */
    private static String written(String group) {
        return group.replace(' ', '_');
    }

    private static int group(CommandSourceStack source, String written) {
        String name = written.strip().replaceFirst("^#", "");
        ChestRule<Item> rule = Tally.rules().rule(List.of("#" + name));
        if (!rule.isRule()) {
            source.sendFailure(Component.literal("There is no group or item tag called " + name + "."));
            return 0;
        }
        RuleCompiler<Item> rules = Tally.rules().compiler();
        Groups.Group group = rules.builtInGroup(name);
        String about = group == null ? "" : group.about() + ". ";
        source.sendSuccess(() -> Component.literal("#" + rules.fullTagName(name) + ": " + about + count(rule.accepted().size(), "item") + ": ")
                .append(RuleSummary.describe(rule, GROUP_ITEMS_SHOWN)), false);
        return rule.accepted().size();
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
        if (storage.isDestination() && !storage.ledgers().isEmpty()) {
            source.sendSuccess(() -> describeLedgers(storage.ledgers()), false);
        } else if (storage.isSource() && !storage.ledgers().isEmpty()) {
            source.sendSuccess(() -> Component.literal(count(storage.ledgers().size(), "ledger")
                    + " inside: a ledger says nothing in a copper chest, and golems leave it there."), false);
        }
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
                    ? "A barrel without a rule: golems leave it alone."
                    : "No rule: takes items it already holds, or anything while it's empty.");
        }
        MutableComponent text = Component.literal(rule.isDump() ? "A dump, accepts: " : "Accepts " + rule.accepted().size() + " items: ").append(RuleSummary.describe(rule, NAMES_SHOWN));
        if (!storage.takesOnlyByRule()) {
            text.append(", and more of what it already holds");
        }
        Set<String> listed = storage.ledgers().stream().flatMap(ledger -> ledger.listLines().stream()).collect(Collectors.toSet());
        List<LineStatus> statuses = rule.statuses();
        for (int line = 0; line < statuses.size(); line++) {
            if (statuses.get(line) == LineStatus.NOT_UNDERSTOOD && !listed.contains(rule.lines().get(line))) {
                text.append(Component.literal("\nNot understood: \"" + rule.lines().get(line) + "\""));
            }
        }
        return text;
    }

    private static Component describeLedgers(List<Ledger> ledgers) {
        List<String> items = ledgers.stream().flatMap(ledger -> ledger.items().stream()).distinct().toList();
        MutableComponent text = Component.literal(count(ledgers.size(), "ledger") + " inside: ");
        if (!TallyConfig.get().ledgers) {
            return text.append("golems pay no attention, as \"ledgers\" is false in config/tally.json.");
        }
        text.append(items.isEmpty() ? Component.literal("nothing listed") : LedgerText.summary(items, NAMES_SHOWN));
        for (Ledger ledger : ledgers) {
            if (!ledger.rule().isEmpty()) {
                boolean understood = Tally.rules().rule(ledger.ruleLines()).isRule();
                text.append(understood ? "\nThe name of a ledger counts like a sign: " : "\nThe name of a ledger isn't understood: ").append(ledger.rule());
            }
        }
        List<String> gone = items.stream().filter(id -> Ledger.itemOf(id) == null).toList();
        if (!gone.isEmpty()) {
            text.append("\nListed, but not in this game: " + String.join(", ", gone));
        }
        return text;
    }

    private static int golemsInRange(ServerPlayer player, Storage storage) {
        TallyConfig config = TallyConfig.get();
        AABB area = new AABB(storage.pos()).inflate(config.searchRadius, config.verticalSearchRadius, config.searchRadius);
        return player.level().getEntitiesOfClass(CopperGolem.class, area).size();
    }
}
