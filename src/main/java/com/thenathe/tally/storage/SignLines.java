package com.thenathe.tally.storage;

import com.thenathe.tally.rules.LineStatus;
import java.util.Collections;
import java.util.List;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.entity.SignText;

/**
 * What the golems make of each line of a sign, front lines first.
 *
 * @param statuses one per line, or empty when the sign is no rule in effect and keeps its own colours
 */
public record SignLines(List<LineStatus> statuses) {
    public static final SignLines PLAIN = new SignLines(List.of());
    /** Players see colours that the settings have since changed. Equal to no real sign, so it is sent again. */
    static final SignLines OUTDATED = new SignLines(List.of(LineStatus.BLANK));

    public List<LineStatus> side(SignTextSlot side) {
        if (statuses.isEmpty()) {
            return Collections.nCopies(SignText.LINES, LineStatus.BLANK);
        }
        int start = side.ordinal() * SignText.LINES;
        return statuses.subList(start, start + SignText.LINES);
    }
}
