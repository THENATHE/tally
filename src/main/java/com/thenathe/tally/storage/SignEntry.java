package com.thenathe.tally.storage;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.SignBlockEntity;

/** A loaded sign, the blocks it is attached to, and its plain text. */
final class SignEntry {
    final SignBlockEntity blockEntity;
    final BlockPos pos;
    List<BlockPos> attachedTo;
    private List<String> lines;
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
    }

    /** The four front lines, then the four back lines, as typed. */
    List<String> lines() {
        if (lines == null) {
            lines = SignTexts.plainLines(blockEntity);
        }
        return lines;
    }
}
