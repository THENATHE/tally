package com.thenathe.tally.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.tally.config.TallyConfig;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

/** All lines of a sign are one statement: where they break makes no difference, except after an underscore. */
class SignTextTest {
    private static final TallyConfig SETTINGS = new TallyConfig();
    private static final RuleCompiler<String> COMPILER = new RuleCompiler<>(GameItems.WITH_REAL_TAGS, SETTINGS.aliases,
            new HashSet<>(SETTINGS.ignoredWords), Groups.builtIn(SETTINGS.ownAliases()));

    private static ChestRule<String> rule(List<String> lines) {
        return COMPILER.compile(lines);
    }

    private static ChestRule<String> rule(String... lines) {
        return rule(List.of(lines));
    }

    private static List<String> sign(String... lines) {
        List<String> all = new ArrayList<>(List.of(lines));
        all.addAll(Collections.nCopies(8 - lines.length, ""));
        return all;
    }

    private static void assertSame(ChestRule<String> expected, ChestRule<String> actual, String message) {
        assertEquals(expected.accepted(), actual.accepted(), message);
        assertEquals(expected.isRule(), actual.isRule(), message);
    }

    @Test
    void lineBreaksAreCommas() {
        List<List<String>> statements = List.of(
                List.of("#iron", "-#armor", "poppy", "-#iron_tools"),
                List.of("spruce logs", "=stone", "#wool", "-red"),
                List.of("spruce -leaves", "birch", "#Dump", "-dirt"),
                List.of("-#ores", "-#logs", "-stone", "-#food"),
                List.of("*", "iron", "-door", "\"Iron Bars\""),
                List.of("#iron", "blorp", "-#armor", "gold"),
                List.of("-leaves", "blorp", "-logs", "-planks"),
                List.of("blorp", "Welcome home", "blurb", "zzz"));
        for (List<String> rules : statements) {
            ChestRule<String> oneLine = rule(String.join(", ", rules));
            // Every way to break four rules into lines: after a rule there is a new line, or a comma.
            for (int breaks = 0; breaks < 8; breaks++) {
                StringBuilder text = new StringBuilder(rules.getFirst());
                for (int next = 1; next < 4; next++) {
                    text.append((breaks & 1 << next - 1) != 0 ? "\n" : ", ").append(rules.get(next));
                }
                List<String> lines = List.of(text.toString().split("\n"));
                assertSame(oneLine, rule(lines), lines.toString());
                assertSame(oneLine, rule(sign(lines.toArray(String[]::new))), lines.toString());
            }
            for (int onFront = 0; onFront <= 4; onFront++) {
                List<String> both = new ArrayList<>(Collections.nCopies(8, ""));
                for (int rule = 0; rule < 4; rule++) {
                    both.set(rule < onFront ? rule : 4 + rule - onFront, rules.get(rule));
                }
                assertSame(oneLine, rule(both), both.toString());
            }
        }
    }

    @Test
    void aSpaceNarrowsAndANewLineAdds() {
        assertEquals(1, rule("#spruce #stairs").accepted().size());
        assertTrue(rule("#spruce", "#stairs").accepted().keySet().containsAll(List.of("spruce_door", "oak_stairs")));
        assertSame(rule("#spruce, #stairs"), rule("#spruce", "#stairs"), "");
    }

    /** Until 0.1.4 a line had to be understood as a whole, or a chest with only that line had no rule. */
    @Test
    void oneUnknownRuleDoesNotSpoilTheOthersOfItsLine() {
        ChestRule<String> rule = rule("#iron, blorp");
        assertTrue(rule.isRule());
        assertEquals(List.of(LineStatus.NOT_UNDERSTOOD), rule.statuses());
        assertEquals(rule("#iron").accepted(), rule.accepted());
        assertFalse(rule("blorp, Welcome home").isRule());
    }

    @Test
    void anUnderscoreAtTheEndGoesOnBelow() {
        assertSame(rule("#light_blue_stained_glass_panes"), rule(sign("#light_blue_", "stained glass panes")), "");
        assertSame(rule("#wither_skeleton_farm"), rule(sign("#wither_skeleton_", "farm")), "");
        assertSame(rule("#wither_skeleton_farm"), rule(sign("#wither_", "skeleton_ ", "farm")), "");
        assertSame(rule("#spruce #stairs"), rule(sign("#spruce_", "#stairs")), "");
        assertSame(rule("#iron -#armor"), rule(sign("#iron_", "-#armor")), "");
        assertSame(rule("spruce logs"), rule(sign("spruce_", "logs")), "");
        assertSame(rule("#iron, -#iron_tools, gold"), rule(sign("#iron, -#iron_", "tools, gold")), "");
        assertEquals(List.of(LineStatus.UNDERSTOOD, LineStatus.UNDERSTOOD, LineStatus.NOT_UNDERSTOOD, LineStatus.NOT_UNDERSTOOD),
                rule("#red_", "wool", "#red_", "blorp").statuses());
    }

    @Test
    void onlyAnUnderscoreInItsPlaceJoinsLines() {
        assertSame(rule("spruce, logs"), rule(sign("_spruce_", "logs")), "a frame");
        assertSame(rule("spruce, logs"), rule(sign("spruce", "____", "logs")), "a rule under a heading");
        assertSame(rule("spruce, logs"), rule(sign("spruce __", "logs")), "decoration");
        assertSame(rule("spruce, logs"), rule(sign("spruce_", "", "logs")), "an empty line between");
        assertSame(rule("spruce, logs"), rule(List.of("", "", "", "spruce_", "logs", "", "", "")), "the front doesn't go on on the back");
        List<String> twoSigns = new ArrayList<>(sign("", "", "", "", "", "", "", "spruce_"));
        twoSigns.addAll(sign("logs"));
        assertSame(rule("spruce, logs"), rule(twoSigns), "nor one sign on another");
        assertSame(rule("spruce"), rule("spruce_"), "nothing below");
        assertSame(rule("spruce"), rule(sign("spruce_")), "nothing below");
    }

    /** What the server tells a client about other chests has no empty lines and must still read the same. */
    @Test
    void joinedLinesCanBeSentAsOne() {
        List<String> lines = new ArrayList<>(sign("#light_blue_", "wool", "", "spruce_"));
        lines.addAll(sign("#iron_", "", "-#iron_", "armor", "=stone"));
        List<String> sent = RuleCompiler.statements(lines).stream().map(RuleCompiler.Statement::text).filter(text -> !text.isBlank()).toList();
        assertEquals(List.of("#light_blue_wool", "spruce", "#iron", "-#iron_armor", "=stone"), sent);
        assertSame(rule(lines), rule(sent), "");
    }

    /** Signs on one chest are read one after the other, so an exclusion on one counts for all of them. */
    @Test
    void severalSignsAreOneStatement() {
        List<String> chest = new ArrayList<>(sign("#iron"));
        chest.addAll(sign("-#armor", "#diamond"));
        assertSame(rule("#iron, #diamond, -#armor"), rule(chest), "");
    }
}
