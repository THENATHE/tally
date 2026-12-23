package com.thenathe.tally.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.tally.config.TallyConfig;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Names with a namespace, and {@code m:} for {@code minecraft:}. */
class NamespaceTest {
    private static final RuleCompiler<String> COMPILER = compiler(GameItems.WITH_REAL_TAGS, new TallyConfig());
    /** With a mod that is called "m". It has a tag and an item of the same name as the game, and a tag the game lacks. */
    private static final RuleCompiler<String> BESIDE_M = compiler(ItemVocabulary.<String>builder()
            .item("stone", "minecraft", "stone", "Stone")
            .item("dirt", "minecraft", "dirt", "Dirt")
            .item("oak_planks", "minecraft", "oak_planks", "Oak Planks")
            .item("m:stone", "m", "stone", "")
            .item("m:gear", "m", "gear", "")
            .tag("minecraft:planks", List.of("oak_planks"))
            .tag("minecraft:grounds", List.of("dirt"))
            .tag("m:planks", List.of("m:gear"))
            .tag("m:gears", List.of("m:gear"))
            .build(), new TallyConfig());

    private static RuleCompiler<String> compiler(ItemVocabulary<String> vocabulary, TallyConfig settings) {
        return new RuleCompiler<>(vocabulary, settings.aliases, new HashSet<>(settings.ignoredWords), Groups.builtIn(settings.ownAliases()));
    }

    private static ChestRule<String> rule(String... lines) {
        return COMPILER.compile(List.of(lines));
    }

    private static Set<String> accepted(String... lines) {
        return rule(lines).accepted().keySet();
    }

    /** The same items, equally specific, and the same colour. */
    private static void assertSame(String expected, String actual) {
        ChestRule<String> first = rule(expected.split("\n"));
        ChestRule<String> second = rule(actual.split("\n"));
        assertEquals(first.accepted(), second.accepted(), actual);
        assertEquals(first.statuses(), second.statuses(), actual);
        assertEquals(first.isRule(), second.isRule(), actual);
    }

    @Test
    void namespacesWorkWhereverANameCanStand() {
        assertEquals(accepted("#planks"), accepted("#minecraft:planks"));
        assertEquals(Set.of("stone"), accepted("minecraft:stone"));
        for (String same : List.of("=minecraft:stone", "\"minecraft:stone\"", "MineCraft:Stone", "[minecraft:stone]", "blorp, minecraft:stone")) {
            assertEquals(Set.of("stone"), accepted(same), same);
        }
        assertSame("#logs spruce", "#minecraft:logs spruce");
        assertSame("#logs spruce", "spruce #minecraft:logs");
        assertEquals(Set.of("spruce_stairs"), accepted("#spruce #minecraft:stairs"));
        assertEquals(Set.of("spruce_stairs"), accepted("#minecraft:stairs #spruce"));

        assertFalse(accepted("#spruce -#minecraft:planks").contains("spruce_planks"));
        assertSame("#spruce -#planks", "#spruce -#minecraft:planks");
        assertSame("#spruce, -#planks", "#spruce, -#minecraft:planks");
        assertSame("#spruce\n-spruce_door", "#spruce\n-minecraft:spruce_door");
        assertSame("#spruce -spruce_door", "#spruce -minecraft:spruce_door");
        assertSame("#spruce\n-spruce_door", "#spruce\n!=minecraft:spruce_door");

        assertSame("=stone_\nbricks", "minecraft:stone_\nbricks");
        assertSame("#spruce_\nlogs", "#minecraft:spruce_\nlogs");
        assertSame("#spruce_\n-#logs", "#spruce_\n-#minecraft:logs");
        assertSame("#minecraft:spruce_logs", "#minecraft:spruce logs");
    }

    @Test
    void everyNamespaceWorksTheSame() {
        assertEquals(Set.of("mod:spruce_table"), accepted("mod:spruce_table"));
        assertEquals(Set.of("mod:spruce_table"), accepted("=Mod:spruce_table"));
        assertEquals(Set.of("mod:spruce_table"), accepted("mod:spruce_", "table"));
        assertFalse(accepted("#spruce", "-mod:spruce_table").contains("mod:spruce_table"));
        assertFalse(accepted("#spruce -mod:spruce_table").contains("mod:spruce_table"));
        assertEquals(Set.of("oak_planks", "gear"), BesideMod.accepted("#somemod:parts", "#planks"));
        assertEquals(Set.of("oak_planks"), BesideMod.accepted("#somemod:parts #minecraft:planks"));
        assertEquals(Set.of("gear"), BesideMod.accepted("#somemod:parts -#minecraft:planks"));
        assertEquals(Set.of("gear"), BesideMod.accepted("#somemod:parts gear"));

        assertEquals(accepted("#c:ingots iron"), accepted("iron #c:ingots"));
        assertEquals(Set.of("iron_ingot"), accepted("#c:ingots/iron"));
        assertFalse(accepted("#iron", "-#c:ingots").contains("iron_ingot"));
        assertEquals(accepted("#copper"), accepted("#tally:copper"));
        assertFalse(accepted("#iron -#tally:iron_ore").contains("iron_ore"));
    }

    /** Written on a sign by somebody whose mod has a tag of its own. */
    private static final class BesideMod {
        private static final RuleCompiler<String> COMPILER = compiler(ItemVocabulary.<String>builder()
                .item("oak_planks", "minecraft", "oak_planks", "Oak Planks")
                .item("gear", "somemod", "gear", "")
                .tag("minecraft:planks", List.of("oak_planks"))
                .tag("somemod:parts", List.of("oak_planks", "gear"))
                .build(), new TallyConfig());

        static Set<String> accepted(String... lines) {
            return COMPILER.compile(List.of(lines)).accepted().keySet();
        }
    }

    @Test
    void aNamespaceNeverMeansAGroupOrTwoNames() {
        for (String nothing : List.of("#minecraft:iron_tools", "#m:iron_tools", "#c:iron_tools", "#tally:iron_tools", "#minecraft:iron", "#m:iron", "#minecraft:iron_farm",
                "#minecraft:iron tools", "#m:oak_leaves", "minecraft:iron", "m:iron", "tally:iron", "minecraft: stone", "m: stone", "m:", "#m:", "m:*", "#m:dump", "#minecraft:")) {
            assertEquals(List.of(LineStatus.NOT_UNDERSTOOD), rule(nothing).statuses(), nothing);
            assertFalse(rule(nothing).isRule(), nothing);
        }
        assertEquals(8, accepted("#m:copper").size());
        assertEquals(121, accepted("#copper").size());
    }

    @Test
    void theShortFormIsTheLongOne() {
        List<String> names = new ArrayList<>();
        for (String tag : GameItems.WITH_REAL_TAGS.tagIds()) {
            if (tag.startsWith("minecraft:")) {
                names.add("#" + tag);
            }
        }
        assertTrue(names.size() > 150);
        for (ItemVocabulary.Entry<String> entry : GameItems.WITH_REAL_TAGS.entries()) {
            if (entry.namespace().equals("minecraft")) {
                names.add("minecraft:" + entry.path());
            }
        }
        for (String name : names) {
            String shorter = name.replace("minecraft:", "m:");
            assertTrue(rule(name).isRule(), name);
            assertSame(name, shorter);
            assertSame("-" + name, "-" + shorter);
            assertSame("#building -" + name, "#building -" + shorter);
            assertSame("spruce\n" + name, "spruce\n" + shorter);
        }
        for (String line : List.of("=minecraft:stone", "#minecraft:logs spruce", "#spruce #minecraft:stairs", "#minecraft:plank", "#MINECRAFT:Planks", "Minecraft:Stone",
                "#minecraft:spruce_\nlogs", "minecraft:stone_\nbricks", "#minecraft:small flowers", "\"minecraft:stone\"", "-minecraft:stone", "!#minecraft:planks", "minecraft:blorp",
                "#minecraft:blorp", "#minecraft:logs -#minecraft:spruce_logs, minecraft:dirt, -minecraft:oak_log")) {
            assertSame(line, line.replaceAll("(?i)minecraft:", "m:"));
            assertSame(line, line.replaceAll("(?i)minecraft:", "M:"));
        }
    }

    @Test
    void aliasesCanUseIt() {
        TallyConfig settings = new TallyConfig();
        settings.aliases.put("mine", List.of("#m:planks", "m:stone", "-m:oak_planks"));
        settings.aliases.put("written out", List.of("#minecraft:planks", "minecraft:stone", "-minecraft:oak_planks"));
        RuleCompiler<String> compiler = compiler(GameItems.WITH_REAL_TAGS, settings);
        assertEquals(compiler.matches("#written_out"), compiler.matches("#mine"));
        assertTrue(compiler.matches("mine").contains("stone"));
        assertFalse(compiler.aliasRulesNotUnderstood().containsKey("mine"));
    }

    @Test
    void aModCalledMComesFirstForWhatItHas() {
        assertEquals(Set.of("m:gear"), BESIDE_M.matches("#m:planks"));
        assertEquals(Set.of("m:gear"), BESIDE_M.matches("#m:gear"));
        assertEquals(Set.of("dirt"), BESIDE_M.matches("#m:grounds"));
        assertEquals(Set.of("m:stone"), BESIDE_M.matches("m:stone"));
        assertEquals(Set.of("m:stone"), BESIDE_M.matches("=m:stone"));
        assertEquals(Set.of("dirt"), BESIDE_M.matches("m:dirt"));
        assertEquals(Set.of("oak_planks"), BESIDE_M.matches("#minecraft:planks"));
        assertEquals("m:planks", BESIDE_M.fullTagName("m:planks"));
        assertEquals("minecraft:grounds", BESIDE_M.fullTagName("M:grounds"));
        assertTrue(BESIDE_M.vocabulary().hasNamespace("m"));
        assertFalse(GameItems.WITH_REAL_TAGS.hasNamespace("m"));
        assertEquals("minecraft:planks", COMPILER.fullTagName("m:planks"));
        assertEquals("iron_tools", COMPILER.fullTagName("iron_tools"));
    }

    @Test
    void theHelperCompletesTheFormThatWasStarted() {
        assertEquals("#m:planks", suggestions("#m:pla").getFirst());
        assertEquals("#minecraft:planks", suggestions("#minecraft:pla").getFirst());
        assertEquals("-#m:planks", suggestions("-#m:pla").getFirst());
        assertEquals("#spruce -#m:planks", suggestions("#spruce -#m:pla").getFirst());
        assertEquals("m:spruce_log", suggestions("m:spruce_lo").getFirst());
        assertEquals("sand, -m:spruce_log", suggestions("sand, -M:spruce_lo").getFirst());
        assertEquals("minecraft:spruce_log", suggestions("minecraft:spruce_lo").getFirst());
        assertEquals("mod:spruce_table", suggestions("mod:spr").getFirst());
        assertEquals(8, suggestions("#m:").size());
        assertTrue(suggestions("#m:").stream().allMatch(line -> line.startsWith("#m:")));
        assertTrue(suggestions("m:").stream().allMatch(line -> line.startsWith("m:")));
        assertTrue(suggestions("#m").stream().noneMatch(line -> line.contains(":")), "before the colon it can still be any name");
    }

    private static List<String> suggestions(String line) {
        return new RuleCompletions<>(COMPILER).complete(line, 8).stream().map(RuleCompletions.Completion::line).toList();
    }
}
