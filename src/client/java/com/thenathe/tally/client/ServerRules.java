package com.thenathe.tally.client;

import com.google.gson.JsonParseException;
import com.thenathe.tally.config.TallyConfig;
import com.thenathe.tally.network.HelperNetworking;
import com.thenathe.tally.rules.Groups;
import com.thenathe.tally.rules.RuleBook;
import com.thenathe.tally.rules.RuleCompletions;
import com.thenathe.tally.storage.SignAttachment;
import com.thenathe.tally.storage.SignTexts;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

/**
 * The rule language of the server the player is on: the same code as the server's, fed with the server's aliases and
 * the item tags it synced. Nothing is known, and the helper stays away, on a server without Tally.
 */
final class ServerRules {
    private static HelperNetworking.Settings settings;
    private static RuleBook rules;
    private static RuleCompletions<Item> completions;

    private ServerRules() {
    }

    static void received(HelperNetworking.SettingsPayload payload) {
        try {
            settings = payload.settings();
        } catch (JsonParseException unreadable) {
            settings = null;
        }
        if (settings != null && (settings.aliases() == null || settings.ignoredWords() == null)) {
            // From a version of Tally that says it some other way.
            settings = null;
        }
        tagsChanged();
    }

    static void tagsChanged() {
        rules = null;
        completions = null;
    }

    static void forget() {
        settings = null;
        tagsChanged();
    }

    static boolean areActive() {
        return settings != null && settings.signRules();
    }

    static RuleBook rules() {
        if (rules == null) {
            boolean knowsGroups = settings.groups() != null && settings.groups().sections() != null && settings.groups().ownAliases() != null;
            rules = new RuleBook(settings.aliases(), settings.ignoredWords(), knowsGroups ? settings.groups() : Groups.NONE);
            completions = new RuleCompletions<>(rules.compiler());
        }
        return rules;
    }

    static RuleCompletions<Item> completions() {
        rules();
        return completions;
    }

    /** The blocks of the chest a sign is on, or nothing if golems don't sort into what it is on. */
    static List<BlockPos> chestOf(SignBlockEntity sign) {
        Level level = sign.getLevel();
        for (BlockPos block : SignAttachment.attachedTo(sign.getBlockState(), sign.getBlockPos())) {
            BlockState state = level.getBlockState(block);
            boolean chest = state.is(Blocks.CHEST) || state.is(Blocks.TRAPPED_CHEST);
            if (!chest && !(state.is(Blocks.BARREL) && settings.barrels() != TallyConfig.Barrels.NONE)) {
                continue;
            }
            boolean isDouble = state.getValueOrElse(ChestBlock.TYPE, ChestType.SINGLE) != ChestType.SINGLE;
            return isDouble ? List.of(block, ChestBlock.getConnectedBlockPos(block, state)) : List.of(block);
        }
        return List.of();
    }

    /** The lines of every other rule sign on the same chest. */
    static List<String> linesOfOtherSigns(SignBlockEntity edited, List<BlockPos> chest) {
        Level level = edited.getLevel();
        Set<BlockPos> looked = new LinkedHashSet<>();
        List<String> lines = new ArrayList<>();
        for (BlockPos block : chest) {
            for (Direction direction : Direction.values()) {
                BlockPos beside = block.relative(direction);
                if (looked.add(beside) && !beside.equals(edited.getBlockPos())
                        && level.getBlockEntity(beside) instanceof SignBlockEntity sign
                        && SignAttachment.attachedTo(sign.getBlockState(), beside).contains(block)) {
                    List<String> own = SignTexts.plainLines(sign);
                    if (rules().rule(own).isRule()) {
                        lines.addAll(own);
                    }
                }
            }
        }
        return lines;
    }
}
