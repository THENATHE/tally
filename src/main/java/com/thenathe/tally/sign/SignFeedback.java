package com.thenathe.tally.sign;

import com.thenathe.tally.Tally;
import com.thenathe.tally.config.TallyConfig;
import com.thenathe.tally.rules.ChestRule;
import com.thenathe.tally.rules.LineStatus;
import com.thenathe.tally.storage.SignTexts;
import com.thenathe.tally.storage.Storage;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.SignBlockEntity;

/** One action bar line to whoever just edited a sign on a chest: what the golems made of it. */
public final class SignFeedback {
    private static final int NAMES_SHOWN = 3;
    /** Fewer when the line also says what wasn't understood, or it runs off both sides of a small window. */
    private static final int NAMES_BESIDE_UNKNOWN = 2;

    private SignFeedback() {
    }

    public static void afterEditing(ServerLevel level, SignBlockEntity sign, ServerPlayer player) {
        TallyConfig config = TallyConfig.get();
        if (!config.enabled || !config.signRules || !config.signFeedback) {
            return;
        }
        Storage storage = Tally.index(level).destinationOf(sign);
        List<String> lines = SignTexts.plainLines(sign);
        if (storage != null && lines.stream().anyMatch(line -> !line.isBlank())) {
            player.sendOverlayMessage(message(Tally.rules().rule(lines), storage.rule()));
        }
    }

    /**
     * @param signRule  what this sign says
     * @param chestRule what all signs on the chest and the ledgers in it say together, or null if nothing of that is a rule
     */
    private static Component message(ChestRule<Item> signRule, ChestRule<Item> chestRule) {
        List<String> notUnderstood = new ArrayList<>();
        for (int line = 0; line < signRule.lines().size(); line++) {
            if (signRule.statuses().get(line) == LineStatus.NOT_UNDERSTOOD) {
                notUnderstood.add("\"" + signRule.lines().get(line).strip() + "\"");
            }
        }
        String unknown = notUnderstood.isEmpty() ? "" : notUnderstood.getFirst();
        if (notUnderstood.size() > 1) {
            unknown += " +" + (notUnderstood.size() - 1) + " more";
        }
        if (chestRule == null) {
            return Component.literal("No sorting rule: golems don't know " + unknown).withStyle(ChatFormatting.GRAY);
        }
        MutableComponent message = Component.literal("Golems sort here: ").append(RuleSummary.describe(chestRule, notUnderstood.isEmpty() ? NAMES_SHOWN : NAMES_BESIDE_UNKNOWN));
        if (!notUnderstood.isEmpty()) {
            message.append(Component.literal("; not understood: " + unknown).withStyle(ChatFormatting.RED));
        }
        return message;
    }
}
