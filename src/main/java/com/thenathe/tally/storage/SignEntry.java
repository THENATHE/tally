package com.thenathe.tally.storage;

import com.thenathe.tally.Tally;
import com.thenathe.tally.rules.ChestRule;
import com.thenathe.tally.rules.RuleBook;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.SignBlockEntity;

/** A loaded sign, the blocks it is attached to, and what its text means. */
final class SignEntry {
    private static final int CHARACTERS_PER_UNIT = 64;

    final SignBlockEntity blockEntity;
    final BlockPos pos;
    List<BlockPos> attachedTo;
    private List<String> lines;
    private ChestRule<Item> rule;
    /** The rule book the rule comes from. A reload makes a new one, in which the text may mean something else. */
    private RuleBook readWith;
    /** The line colours players were last sent, or null while nobody has been sent this sign. */
    SignLines shown;

    SignEntry(SignBlockEntity blockEntity) {
        this.blockEntity = blockEntity;
        this.pos = blockEntity.getBlockPos().immutable();
        readState();
    }

    void readState() {
        attachedTo = SignAttachment.attachedTo(blockEntity.getBlockState(), pos);
    }

    void textChanged() {
        lines = null;
        rule = null;
    }

    /** The four front lines, then the four back lines, as typed. */
    List<String> lines() {
        if (lines == null) {
            lines = SignTexts.plainLines(blockEntity);
        }
        return lines;
    }

    /** What the sign says by itself, whether or not it is on a chest. */
    ChestRule<Item> rule() {
        if (!isRead()) {
            readWith = Tally.rules();
            rule = readWith.rule(lines());
        }
        return rule;
    }

    /** Whether {@link #rule()} is at hand; reading a sign takes far longer than anything else the index does. */
    boolean isRead() {
        return rule != null && readWith == Tally.rules();
    }

    /** What reading the sign costs: one for an ordinary sign, more for one that somebody has crammed with text. */
    int readingCost() {
        int characters = 0;
        for (String line : lines()) {
            characters += line.length();
        }
        return 1 + characters / CHARACTERS_PER_UNIT;
    }
}
