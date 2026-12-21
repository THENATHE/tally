package com.thenathe.tally.storage;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;

/** Reads signs as plain text, whatever colours or styles they carry. */
public final class SignTexts {
    private SignTexts() {
    }

    /** The four front lines, then the four back lines. */
    public static List<String> plainLines(SignBlockEntity sign) {
        List<String> lines = new ArrayList<>();
        for (SignTextSlot side : SignTextSlot.values()) {
            for (Component line : sign.getText(side).getMessages(false)) {
                lines.add(line.getString());
            }
        }
        return List.copyOf(lines);
    }
}
