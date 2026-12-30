package com.thenathe.tally.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TallyConfigTest {
    @Test
    void onlyAliasesTheOwnerWroteAreTheOwners() {
        assertEquals(Set.of(), TallyConfig.fromJson(new TallyConfig().toJson()).ownAliases());
        TallyConfig settings = new TallyConfig();
        settings.aliases.put("snacks", List.of("cookie"));
        settings.aliases.put("food", List.of("#c:foods"));
        settings.aliases.put("spruce", List.of());
        settings.aliases.remove("tools");
        assertEquals(Set.of("snacks", "food", "spruce"), TallyConfig.fromJson(settings.toJson()).ownAliases());
    }

    @Test
    void settingsSurviveBeingWrittenAndRead() {
        TallyConfig settings = new TallyConfig();
        settings.searchRadius = 20;
        settings.barrels = TallyConfig.Barrels.ALL;
        settings.workingColor = "gold";
        settings.aliases.put("snacks", new ArrayList<>(List.of("cookie", "-cake")));

        TallyConfig read = TallyConfig.fromJson(settings.toJson());

        assertEquals(20, read.searchRadius);
        assertEquals(TallyConfig.Barrels.ALL, read.barrels);
        assertEquals("gold", read.workingColor);
        assertEquals(settings.aliases, read.aliases);
        assertEquals(settings.toJson(), read.toJson());
    }

    @Test
    void missingSettingsKeepTheirDefaults() {
        TallyConfig read = TallyConfig.fromJson("{\"searchRadius\": 12}");

        assertEquals(12, read.searchRadius);
        assertEquals(4, read.reachHeight);
        assertEquals(20, read.interactionTicks);
        assertEquals(2.0, read.speedMultiplier);
        assertTrue(read.signColors);
        assertFalse(read.aliases.isEmpty());
        assertTrue(read.ledgers);
        assertTrue(read.ledgerQuickAdd);
        assertEquals(54, read.ledgerSize);
    }

    @Test
    void aLedgerNeverHasMoreEntriesThanItsScreenHasSlots() {
        assertEquals(54, TallyConfig.fromJson("{\"ledgerSize\": 500}").ledgerSize);
        assertEquals(1, TallyConfig.fromJson("{\"ledgerSize\": 0}").ledgerSize);
        assertEquals(9, TallyConfig.fromJson("{\"ledgerSize\": 9}").ledgerSize);
    }

    @Test
    void nonsenseIsBroughtBackInRange() {
        TallyConfig read = TallyConfig.fromJson("""
                {"searchRadius": 5000, "reachHeight": -3, "carryAmount": -1, "interactionTicks": 0, "speedMultiplier": 50, "barrels": "SOMETIMES",
                 "workingColor": "greenish", "ignoredWords": null, "aliases": {"food": null}}""");

        assertEquals(64, read.searchRadius);
        assertEquals(1, read.reachHeight);
        assertEquals(0, read.carryAmount);
        assertEquals(10, read.interactionTicks);
        assertEquals(4.0, read.speedMultiplier);
        assertEquals(TallyConfig.Barrels.SIGNED, read.barrels);
        assertEquals(new TallyConfig().workingColor, read.workingColor);
        assertTrue(read.ignoredWords.isEmpty());
        assertTrue(read.aliases.isEmpty());
    }

    @Test
    void oneBadSettingDoesNotCostTheOthers() {
        TallyConfig read = TallyConfig.fromJson("""
                {"searchRadius": 20, "verticalSearchRadius": "high", "carryAmount": 1.5, "reachHeight": [3], "settleTicks": 99999999999,
                 "speedMultiplier": NaN, "signColors": "nope", "signFeedback": "false", "signRules": 1, "ignoredWords": "all", "searchRadios": 3,
                 "barrels": "all", "aliases": {"snacks": ["cookie"], "sweets": "sugar", "odd": {"a": 1}, "nested": [["bread"]]}}""");
        TallyConfig defaults = new TallyConfig();

        assertEquals(20, read.searchRadius);
        assertEquals(defaults.verticalSearchRadius, read.verticalSearchRadius);
        assertEquals(defaults.carryAmount, read.carryAmount);
        assertEquals(defaults.reachHeight, read.reachHeight);
        assertEquals(defaults.settleTicks, read.settleTicks);
        assertEquals(defaults.speedMultiplier, read.speedMultiplier);
        assertTrue(read.signColors);
        assertFalse(read.signFeedback);
        assertTrue(read.signRules);
        assertEquals(defaults.ignoredWords, read.ignoredWords);
        assertEquals(TallyConfig.Barrels.ALL, read.barrels);
        assertEquals(Map.of("snacks", List.of("cookie"), "sweets", List.of("sugar")), read.aliases);
    }

    @Test
    void ignoredWordsWorkInAnyCase() {
        assertEquals(List.of("everything", "else"), TallyConfig.fromJson("{\"ignoredWords\": [\"Everything\", \" ELSE \"]}").ignoredWords);
    }

    @Test
    void whatIsNotAnObjectIsRefused() {
        for (String json : List.of("[]", "20", "{\"searchRadius\": 20", "{\"searchRadius\" 20}")) {
            assertThrows(JsonParseException.class, () -> TallyConfig.fromJson(json), json);
        }
    }

    @Test
    void anEmptyFileIsNotTakenForSettings() {
        assertNull(TallyConfig.fromJson(""));
    }
}
