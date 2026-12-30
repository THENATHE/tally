package com.thenathe.tally.ledger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class LedgerTextTest {
    @BeforeAll
    static void loadItems() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static List<String> description(List<String> items) {
        return LedgerText.description(items, false).stream().map(Component::getString).toList();
    }

    @Test
    void namesTheItems() {
        assertEquals(List.of("Golems bring to the chest it is in:", "Iron Ingot, Potion, gone:thing", "Right-click to edit the list"),
                description(List.of("minecraft:iron_ingot", "minecraft:potion", "gone:thing")));
    }

    @Test
    void theHintAboutTheCursorGoesWithTheSetting() {
        assertEquals(LedgerText.description(List.of(), false).size() + 1, LedgerText.description(List.of(), true).size());
    }

    @Test
    void longListsWrapAndEndInANumber() {
        List<String> longNames = BuiltInRegistries.ITEM.stream().map(Ledger::idOf).filter(id -> id.length() > 32).limit(Ledger.MAX_ITEMS).toList();
        assertEquals(Ledger.MAX_ITEMS, longNames.size());
        List<String> lines = description(longNames);
        assertTrue(lines.size() <= 21, "too tall for a small window: " + lines.size());
        assertTrue(lines.stream().allMatch(line -> line.length() <= 60), lines.toString());

        int named = lines.subList(1, lines.size() - 2).stream().mapToInt(line -> line.replaceAll(", $", "").split(", ").length).sum();
        assertEquals("+" + (Ledger.MAX_ITEMS - named) + " more", lines.get(lines.size() - 2));
    }

    @Test
    void theSummaryCountsWhatItLeavesOut() {
        List<String> items = List.of("minecraft:stick", "minecraft:stone", "minecraft:dirt");
        assertEquals("Stick, Stone +1 more", LedgerText.summary(items, 2).getString());
        assertEquals("Stick, Stone, Dirt", LedgerText.summary(items, 3).getString());
    }
}
