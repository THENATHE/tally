package com.thenathe.tally.ledger;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.Item;

/** What a ledger says about itself, in its tooltip and in {@code /tally info}. Item names go out as translation keys, so players read them in their language. */
public final class LedgerText {
    /** In characters. The game breaks the lines of a tooltip at 170 pixels over a slot, and not at all in chat. */
    private static final int LINE_WIDTH = 28;
    /** What fits on the screen of a small window. */
    private static final int LINES_OF_NAMES = 14;

    private LedgerText() {
    }

    static List<Component> description(List<String> items, boolean quickAdd) {
        List<Component> lines = new ArrayList<>();
        if (items.isEmpty()) {
            lines.add(line("Nothing on the list yet.", ChatFormatting.GRAY));
            lines.add(line("Put it in a chest and copper", ChatFormatting.GRAY));
            lines.add(line("golems bring what it lists.", ChatFormatting.GRAY));
        } else {
            lines.add(line("Golems bring to its chest:", ChatFormatting.GRAY));
            lines.addAll(names(items));
        }
        lines.add(line("Right-click to edit the list", ChatFormatting.DARK_GRAY));
        if (quickAdd) {
            lines.add(line("On the cursor: left-click an", ChatFormatting.DARK_GRAY));
            lines.add(line("item to add or remove it", ChatFormatting.DARK_GRAY));
        }
        return lines;
    }

    /** "Iron Ingot, Gold Ingot +3 more" */
    public static Component summary(List<String> items, int namesShown) {
        MutableComponent text = Component.empty();
        for (int index = 0; index < Math.min(namesShown, items.size()); index++) {
            text.append(index > 0 ? ", " : "").append(name(items.get(index)));
        }
        return items.size() > namesShown ? text.append(" +" + (items.size() - namesShown) + " more") : text;
    }

    /** Several names to a line; what doesn't fit is only counted. */
    private static List<Component> names(List<String> items) {
        List<Component> lines = new ArrayList<>();
        MutableComponent line = line("", ChatFormatting.WHITE);
        int width = 0;
        for (int index = 0; index < items.size(); index++) {
            Component name = name(items.get(index));
            int nameWidth = name.getString().length() + 2;
            if (width > 0 && width + nameWidth > LINE_WIDTH) {
                lines.add(line);
                if (lines.size() == LINES_OF_NAMES) {
                    lines.add(line("+" + (items.size() - index) + " more", ChatFormatting.WHITE));
                    return lines;
                }
                line = line("", ChatFormatting.WHITE);
                width = 0;
            }
            line.append(name);
            if (index < items.size() - 1) {
                line.append(", ");
            }
            width += nameWidth;
        }
        lines.add(line);
        return lines;
    }

    /** The plain name of the item: "Potion", not that of a particular one. */
    static Component name(String id) {
        Item item = Ledger.itemOf(id);
        return item == null ? Component.literal(id) : Component.translatable(item.getDescriptionId());
    }

    static MutableComponent line(String text, ChatFormatting color) {
        return Component.literal(text).withStyle(style -> style.withColor(color).withItalic(false));
    }
}
