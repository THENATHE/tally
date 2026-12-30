package com.thenathe.tally.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.tally.ledger.Ledger;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import org.junit.jupiter.api.Test;

/** What a ledger's list means when it is read as the lines of a sign. */
class LedgerRulesTest {
    private static final RuleCompiler<String> COMPILER = new RuleCompiler<>(GameItems.VOCABULARY, Map.of(), Set.of("all"));

    private static ChestRule<String> rule(List<String> signLines, String... items) {
        List<String> lines = new ArrayList<>(signLines);
        lines.addAll(new Ledger(List.of(items), "").listLines());
        return COMPILER.compile(lines);
    }

    @Test
    void everyItemOfTheGameMeansOnlyItself() {
        BuiltInRegistries.ITEM.keySet().stream().filter(id -> !id.getPath().equals("air")).forEach(id ->
                assertEquals(Map.of(id.getPath(), Specificity.EXACT), rule(List.of(), id.toString()).accepted(), id.toString()));
    }

    @Test
    void aFullListIsUnderstoodToTheLastItem() {
        List<String> ids = BuiltInRegistries.ITEM.keySet().stream().map(Object::toString).filter(id -> id.length() > 32).limit(Ledger.MAX_ITEMS).toList();
        Ledger ledger = new Ledger(ids, "");
        assertTrue(ledger.listLines().stream().allMatch(line -> line.length() <= RuleCompiler.MAX_LINE_LENGTH));
        assertEquals(0, ledger.listLines().size() % 4);
        assertEquals(Ledger.MAX_ITEMS, COMPILER.compile(ledger.listLines()).accepted().size());
    }

    @Test
    void anIdNoSignCouldHaveIsLeftOut() {
        assertEquals(Set.of("stick"), rule(List.of(), "Not an id, -*", "minecraft:stick").accepted().keySet());
        assertFalse(rule(List.of(), "gone:thing").isRule());
    }

    @Test
    void anIdLongerThanALineIsLeftOut() {
        String endless = "gone:" + "x".repeat(RuleCompiler.MAX_LINE_LENGTH);
        List<String> lines = new Ledger(List.of("minecraft:dirt", endless, "minecraft:stick"), "").listLines();
        assertTrue(lines.stream().allMatch(line -> line.length() <= RuleCompiler.MAX_LINE_LENGTH), lines.toString());
        assertEquals(Set.of("dirt", "stick"), COMPILER.compile(lines).accepted().keySet());
    }

    @Test
    void anIdThatEndsWithAnUnderscoreStaysApart() {
        String[] ids = new String[12];
        for (int index = 0; index < 11; index++) {
            ids[index] = "gone:" + "x".repeat(30) + "_" + index + "_";
        }
        ids[11] = "minecraft:stick";
        assertEquals(Set.of("stick"), rule(List.of(), ids).accepted().keySet());
    }

    @Test
    void signsAndListsAreOneStatement() {
        List<String> sign = List.of("Spruce Logs", "-=spruce_log", "", "");
        ChestRule<String> both = rule(sign, "minecraft:stick", "minecraft:spruce_log");
        assertEquals(Set.of("stick", "stripped_spruce_log"), both.accepted().keySet());
        assertEquals(Specificity.EXACT, both.specificityOf("stick"));
        assertNull(both.specificityOf("spruce_log"));
    }

    @Test
    void aLineThatEndsUnfinishedDoesNotReachIntoTheList() {
        assertEquals(Set.of("stick", "bedrock"), rule(List.of("", "", "", "bedrock_"), "minecraft:stick").accepted().keySet());
    }

    @Test
    void theNameCountsLikeALineOfASign() {
        assertTrue(COMPILER.compile(new Ledger(List.of(), "#logs, -spruce_log").ruleLines()).accepted().containsKey("oak_log"));
        assertEquals(List.of(), new Ledger(List.of(), "").ruleLines());
    }
}
