package com.thenathe.tally.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class TallyConfigTest {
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
    void anEmptyFileIsNotTakenForSettings() {
        assertNull(TallyConfig.fromJson(""));
    }
}
