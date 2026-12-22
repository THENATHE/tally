package com.thenathe.tally.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.tally.rules.Specificity.Tier;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class RuleCompilerTest {
    private static final Map<String, List<String>> ALIASES = Map.of(
            "food", List.of("#c:foods"),
            "tools", List.of("#c:tools"),
            "wood", List.of("#logs", "#planks"),
            "mob drops", List.of("=bone", "=string"),
            "redstone", List.of("repeater", "lever"),
            "loop", List.of("food"),
            "misc", List.of("*"),
            "other", List.of("*"));
    private static final RuleCompiler<String> COMPILER =
            new RuleCompiler<>(GameItems.VOCABULARY, ALIASES, Set.of("all", "the", "other", "stuff"));

    private static ChestRule<String> rule(String... lines) {
        return COMPILER.compile(List.of(lines));
    }

    private static Set<String> accepted(String... lines) {
        return rule(lines).accepted().keySet();
    }

    private static Tier tier(String item, String... lines) {
        Specificity specificity = rule(lines).specificityOf(item);
        return specificity == null ? null : specificity.tier();
    }

    private static void assertMoreSpecific(String item, String winner, String loser) {
        Specificity first = rule(winner).specificityOf(item);
        Specificity second = rule(loser).specificityOf(item);
        assertTrue(first.compareTo(second) > 0, winner + " " + first + " should beat " + loser + " " + second + " for " + item);
    }

    @Test
    void wordsMatchWhateverTheirCasePluralOrSeparator() {
        Set<String> logs = Set.of("spruce_log", "stripped_spruce_log");
        for (String line : List.of("Spruce Logs", "spruce log", "SPRUCE_LOGS", " spruce   logs ", "spruce-logs", "Logs Spruce")) {
            assertEquals(logs, accepted(line), line);
        }
    }

    @Test
    void oneWordMatchesTheWholeFamily() {
        Set<String> spruce = accepted("Spruce");
        assertTrue(spruce.containsAll(Set.of("spruce_planks", "spruce_stairs", "spruce_slab", "spruce_door", "spruce_sign",
                "spruce_hanging_sign", "spruce_boat", "spruce_chest_boat", "spruce_sapling", "spruce_leaves", "stripped_spruce_wood")));
        assertTrue(spruce.stream().allMatch(item -> item.contains("spruce")));
    }

    @Test
    void theThreeSpruceChests() {
        for (String item : accepted("Spruce")) {
            Specificity logs = rule("Spruce Logs").specificityOf(item);
            Specificity planks = rule("Spruce Planks").specificityOf(item);
            Specificity spruce = rule("Spruce").specificityOf(item);
            if (item.equals("spruce_log") || item.equals("stripped_spruce_log")) {
                assertTrue(logs.compareTo(spruce) > 0, item);
                assertNull(planks, item);
            } else if (item.equals("spruce_planks")) {
                assertTrue(planks.compareTo(spruce) > 0, item);
                assertNull(logs, item);
            } else {
                assertNull(logs, item);
                assertNull(planks, item);
            }
        }
    }

    @Test
    void irregularPluralsWork() {
        assertTrue(accepted("oak leaf").contains("oak_leaves"));
        assertTrue(accepted("torch").contains("soul_torch"));
        assertTrue(accepted("torches").contains("soul_torch"));
        assertTrue(accepted("sweet berries").contains("sweet_berries"));
        assertTrue(accepted("potatoes").contains("baked_potato"));
        assertTrue(accepted("axes").contains("iron_axe"));
        assertTrue(accepted("shulker boxes").contains("red_shulker_box"));
        assertTrue(accepted("bookshelf").contains("chiseled_bookshelf"));
        assertFalse(accepted("glass").contains("lead"));
    }

    @Test
    void anIdAsWrittenIsExactBeforePluralsAre() {
        assertEquals(Tier.EXACT, tier("bricks", "Bricks"));
        assertEquals(Tier.MATCHING, tier("brick", "Bricks"));
        assertEquals(Tier.EXACT, tier("brick", "Brick"));
        assertEquals(Tier.MATCHING, tier("bricks", "Brick"));
        assertEquals(Tier.EXACT, tier("spruce_log", "spruce logs"));
        assertEquals(Tier.MATCHING, tier("stripped_spruce_log", "spruce logs"));
    }

    @Test
    void englishNamesWorkWhereTheIdDiffers() {
        assertEquals(Tier.EXACT, tier("iron_block", "Block of Iron"));
        assertEquals(Tier.EXACT, tier("redstone", "Redstone Dust"));
        assertEquals(Tier.EXACT, tier("experience_bottle", "Bottle o' Enchanting"));
        assertEquals(Tier.EXACT, tier("jack_o_lantern", "Jack o'Lantern"));
    }

    @Test
    void exactFormsMatchOneItem() {
        assertEquals(Set.of("stone"), accepted("=stone"));
        assertEquals(Set.of("stone"), accepted("\"Stone\""));
        assertEquals(Set.of("stone"), accepted("minecraft:stone"));
        assertEquals(Set.of("spruce_log"), accepted("=spruce logs"));
        assertFalse(rule("=nonsense").isRule());
        assertFalse(rule("minecraft:nonsense").isRule());
    }

    @Test
    void tagsWorkWithAndWithoutNamespace() {
        assertTrue(accepted("#logs").contains("oak_log"));
        assertEquals(accepted("#logs"), accepted("#minecraft:logs"));
        assertEquals(accepted("#logs"), accepted("#log"));
        assertTrue(accepted("#ores").contains("iron_ore"));
        assertEquals(accepted("#c:ores"), accepted("#ores"));
        assertFalse(rule("#nothing").isRule());
        assertEquals(Tier.MATCHING, tier("oak_log", "#logs"));
        assertEquals(Tier.MATCHING, tier("spruce_log", "#spruce_logs"));
        assertEquals(Tier.MATCHING, tier("red_wool", "#wool"));
    }

    @Test
    void tagsAndWordsCombine() {
        assertEquals(Set.of("spruce_planks"), accepted("#planks spruce"));
        assertEquals(Tier.MATCHING, tier("spruce_planks", "spruce #planks"));
    }

    @Test
    void aLineOfExclusionsTakesFromTheWholeChest() {
        Set<String> items = accepted("Spruce", "-leaves");
        assertFalse(items.contains("spruce_leaves"));
        assertTrue(items.contains("spruce_stairs"));
        assertFalse(accepted("-spruce logs", "logs").contains("spruce_log"));
        assertTrue(accepted("-spruce logs", "logs").contains("oak_log"));
        assertFalse(accepted("! #planks", "spruce").contains("spruce_planks"));
    }

    @Test
    void anExclusionInsideALineStaysInThatLine() {
        Set<String> items = accepted("Spruce -leaves", "Oak leaves");
        assertFalse(items.contains("spruce_leaves"));
        assertTrue(items.contains("oak_leaves"));
        assertMoreSpecific("spruce_stairs", "spruce -leaves", "spruce");
    }

    @Test
    void onlyExclusionsMeansEverythingElse() {
        ChestRule<String> rule = rule("-leaves");
        assertTrue(rule.isRule());
        assertEquals(Tier.ANYTHING, rule.specificityOf("stone").tier());
        assertNull(rule.specificityOf("oak_leaves"));
    }

    @Test
    void aMisspeltLineBesideExclusionsDoesNotTakeEverything() {
        for (ChestRule<String> rule : List.of(rule("Spurce", "-leaves"), rule("Spurce, -leaves"), rule("-leaves", "Spruce blorp"))) {
            assertTrue(rule.accepted().isEmpty(), rule.lines().toString());
        }
        assertEquals(accepted("-leaves"), accepted("-leaves", "", "-blorp"));
    }

    @Test
    void anyTextCompilesTheSameWayTwice() {
        String[] pieces = {"spruce", "#Dump", "#dump ", "tulip", "Logs", "-", "!", "#", "#logs", "=", "\"", "*", ",", " ", ":", "minecraft:", "stone", "\u00e9\u00df", "\u6728", "\ud83d\ude00",
                "\ud83d", "'", "[", "]", "food", "torches", "glass", "leaves", "\t", "\u0130", "all", "x".repeat(300)};
        Random random = new Random(7);
        for (int round = 0; round < 3000; round++) {
            List<String> lines = Stream.generate(() -> Stream.generate(() -> pieces[random.nextInt(pieces.length)]).limit(random.nextInt(7))
                    .collect(Collectors.joining())).limit(4).toList();
            ChestRule<String> rule = COMPILER.compile(lines);
            assertEquals(4, rule.statuses().size(), lines.toString());
            assertEquals(rule.accepted(), COMPILER.compile(lines).accepted(), lines.toString());
        }
    }

    @Test
    void starTakesEverythingWithTheLowestRank() {
        assertEquals(GameItems.VOCABULARY.all(), accepted("*"));
        assertEquals(Tier.ANYTHING, tier("stone", "*"));
        assertTrue(rule("*").hasCatchAll());
        assertEquals(Tier.EXACT, tier("stone", "*", "stone"));
        assertEquals(Tier.ANYTHING, tier("dirt", "misc"));
        assertFalse(accepted("* -dirt").contains("dirt"));
    }

    @Test
    void aliasesRankByWhatTheyMatch() {
        assertEquals(Tier.MATCHING, tier("bread", "Food"));
        assertEquals(Tier.MATCHING, tier("lever", "Redstone"));
        assertEquals(Tier.EXACT, tier("redstone", "Redstone"));
        assertEquals(Tier.MATCHING, tier("redstone_torch", "Redstone"));
        assertEquals(Tier.MATCHING, tier("repeater", "Redstone"), "its name is Redstone Repeater");
        assertEquals(Set.of("bone", "string"), accepted("Mob drops"));
        assertMoreSpecific("golden_apple", "food", "golden");
        assertMoreSpecific("bone", "mob drops", "#dump");
        assertMoreSpecific("bread", "food", "*");
    }

    @Test
    void aliasesCombineWithWords() {
        assertEquals(Set.of("iron_pickaxe", "iron_axe", "iron_shovel", "iron_hoe"), accepted("Iron tools"));
        assertMoreSpecific("iron_pickaxe", "iron tools", "iron");
        assertMoreSpecific("iron_pickaxe", "iron tools", "tools");
        assertTrue(accepted("Spruce wood").containsAll(Set.of("spruce_wood", "spruce_log", "spruce_planks")));
        assertMoreSpecific("stripped_spruce_log", "spruce logs", "spruce wood");
    }

    @Test
    void anAliasCannotUseAnotherAlias() {
        assertFalse(rule("loop").isRule());
    }

    @Test
    void moreSpecificRulesWinInOrder() {
        List<String> fromExactToVague = List.of("=spruce_log", "spruce logs", "spruce", "wood", "*");
        String item = "stripped_spruce_log";
        assertMoreSpecific("spruce_log", "=spruce_log", "#spruce_logs");
        for (int index = 1; index + 1 < fromExactToVague.size(); index++) {
            assertMoreSpecific(item, fromExactToVague.get(index), fromExactToVague.get(index + 1));
        }
        assertMoreSpecific("spruce_log", "#spruce_logs", "#logs");
        assertMoreSpecific("waxed_cut_copper_stairs", "waxed cut copper", "cut copper");
    }

    @Test
    void theNarrowerRuleWinsWhateverItIsMadeOf() {
        assertTrue(accepted("#small_flowers").containsAll(accepted("Tulip")));
        assertMoreSpecific("red_tulip", "Tulip", "#small_flowers");
        assertMoreSpecific("poppy", "Poppy", "#small_flowers");
        assertMoreSpecific("spruce_planks", "#planks", "spruce");
        assertMoreSpecific("cherry_log", "#logs", "wood");
        assertMoreSpecific("cherry_log", "cherry", "#logs");
        assertMoreSpecific("red_wool", "#wool", "red blue block -red blue, red");
        assertMoreSpecific("bread", "food", "#c:edible");
        assertMoreSpecific("carrot", "#root_vegetables", "food");
    }

    @Test
    void aRuleNeverLosesToOneThatCoversItAndMore() {
        List<String> rules = List.of("tulip", "#small_flowers", "red", "red tulip", "#wool", "wool", "red wool", "spruce", "spruce logs", "#spruce_logs", "#logs", "logs",
                "wood", "spruce wood", "food", "#c:foods", "apple", "tools", "iron tools", "iron", "redstone", "mob drops", "spruce -leaves", "#planks spruce",
                "*", "* -dirt", "-leaves", "=spruce_log", "bricks", "brick");
        for (String narrow : rules) {
            for (String wide : rules) {
                Set<String> covered = accepted(narrow);
                if (covered.size() == accepted(wide).size() || !accepted(wide).containsAll(covered)) {
                    continue;
                }
                for (String item : covered) {
                    // Only naming the item itself comes before that.
                    if (tier(item, wide) != Tier.EXACT) {
                        assertMoreSpecific(item, narrow, wide);
                    }
                }
            }
        }
    }

    @Test
    void exclusionsOnOtherLinesMakeARuleNarrowerToo() {
        assertEquals(rule("Spruce -leaves").accepted(), rule("Spruce", "-leaves").accepted());
    }

    @Test
    void dumpTakesEverythingJustAboveTheCatchAll() {
        for (String line : List.of("#Dump", "#dump", "#DUMP", "[#Dump]", "#Dump all")) {
            assertTrue(rule(line).isDump(), line);
            assertEquals(GameItems.VOCABULARY.all(), accepted(line), line);
        }
        assertMoreSpecific("stone", "#Dump", "*");
        assertMoreSpecific("stone", "#Dump", "-leaves");
        assertMoreSpecific("spruce_stairs", "wood, spruce", "#Dump");
        assertFalse(rule("*").isDump());
        assertTrue(rule("*", "#Dump").isDump());
    }

    @Test
    void dumpGoesWithOtherRulesAndExclusions() {
        assertEquals(Tier.EXACT, tier("sand", "Sand", "#Dump"));
        assertEquals(Tier.DUMP, tier("stone", "Sand", "#Dump"));
        for (ChestRule<String> rule : List.of(rule("#Dump", "-leaves"), rule("#Dump -leaves"), rule("#Dump, -leaves"))) {
            assertNull(rule.specificityOf("oak_leaves"), rule.lines().toString());
            assertEquals(Tier.DUMP, rule.specificityOf("stone").tier(), rule.lines().toString());
        }
    }

    @Test
    void dumpIsOnlyADumpOnItsOwn() {
        for (String line : List.of("#Dump spruce", "#Dump #logs", "-#Dump", "* -#dump", "#minecraft:dump", "dump")) {
            assertEquals(List.of(LineStatus.NOT_UNDERSTOOD), rule(line).statuses(), line);
        }
        RuleCompiler<String> withAlias = new RuleCompiler<>(GameItems.VOCABULARY, Map.of("rest", List.of("#dump")), Set.of());
        assertFalse(withAlias.compile(List.of("rest")).isRule());
    }

    @Test
    void aLineNobodyCouldTypeIsNotRead() {
        assertTrue(rule("sand" + " ".repeat(RuleCompiler.MAX_LINE_LENGTH - 4)).isRule());
        assertFalse(rule("sand" + " ".repeat(RuleCompiler.MAX_LINE_LENGTH - 3)).isRule());
    }

    @Test
    void theBestLineOfAChestCounts() {
        assertEquals(Tier.EXACT, tier("spruce_log", "*", "spruce", "=spruce_log"));
        assertEquals(Tier.MATCHING, tier("spruce_stairs", "*", "spruce", "=spruce_log"));
    }

    @Test
    void severalRulesFitOnOneLine() {
        Set<String> items = accepted("=sand, =gravel");
        assertEquals(Set.of("sand", "gravel"), items);
        assertEquals(List.of(LineStatus.NOT_UNDERSTOOD), rule("sand, blorp").statuses());
    }

    @Test
    void fillerWordsAreIgnored() {
        assertEquals(accepted("Spruce"), accepted("All other spruce stuff"));
        assertEquals(Tier.ANYTHING, tier("stone", "other"));
    }

    @Test
    void fillerWordsAreIgnoredThoughSomeItemsHaveThemInTheirName() {
        assertEquals(accepted("Spruce"), accepted("The spruce"));
        assertEquals(accepted("misc"), accepted("The misc"));
        assertEquals(accepted("#planks"), accepted("the #planks"));
        assertEquals(Tier.EXACT, tier("heart_of_the_sea", "Heart of the Sea"));
        assertEquals(Tier.EXACT, tier("lily_of_the_valley", "All lily of the valley", "lily of the valley"));
        assertEquals(Set.of("heart_of_the_sea", "lily_of_the_valley"), accepted("the"));
    }

    @Test
    void anArrowIsNoExclusion() {
        for (String line : List.of("-> Spruce Logs", "--> Spruce Logs", "Spruce Logs ->", "<- Spruce Logs", "[-> Spruce Logs]", "->Spruce Logs<-")) {
            assertEquals(accepted("spruce logs"), accepted(line), line);
        }
        assertFalse(accepted("Spruce -logs").contains("spruce_log"));
    }

    @Test
    void aliasEntriesThatMatchNothingAreNamed() {
        RuleCompiler<String> compiler = new RuleCompiler<>(GameItems.VOCABULARY,
                Map.of("snacks", List.of("cookie", "#c:fods", "food", "-blorp", "", "*"), "fine", List.of("=stone", "-leaves")), Set.of());
        assertEquals(Map.of("snacks", List.of("#c:fods", "food", "-blorp")), compiler.aliasRulesNotUnderstood());
    }

    @Test
    void plainLabelsAreNoRule() {
        for (String label : List.of("", "   ", "Alex's chest", "Main hall", "KEEP OUT", "<3", "---", "!!!", "-", "#", "=", ",", "\"")) {
            assertFalse(rule(label).isRule(), label);
            assertTrue(accepted(label).isEmpty(), label);
        }
    }

    @Test
    void statusesFollowTheLines() {
        assertEquals(List.of(LineStatus.UNDERSTOOD, LineStatus.BLANK, LineStatus.NOT_UNDERSTOOD, LineStatus.UNDERSTOOD),
                rule("Spruce", "", "blorp", "-leaves").statuses());
        assertEquals(List.of(LineStatus.NOT_UNDERSTOOD), rule("spruce blorp").statuses());
    }

    @Test
    void framesAroundALabelAreDecoration() {
        for (String line : List.of("[Spruce Logs]", "- Spruce Logs -", "=== spruce logs ===", "<spruce logs>")) {
            assertEquals(accepted("spruce logs"), accepted(line), line);
        }
    }

    @Test
    void completionsLeadToUsefulRules() {
        RuleCompletions<String> completions = new RuleCompletions<>(COMPILER);
        List<String> spruce = lines(completions.complete("spr", 6));
        assertEquals("spruce", spruce.getFirst());
        assertTrue(lines(completions.complete("spruce l", 6)).contains("spruce log"));
        assertTrue(lines(completions.complete("Spruce pl", 6)).contains("Spruce planks"));
        assertTrue(lines(completions.complete("#lo", 6)).contains("#logs"));
        assertTrue(lines(completions.complete("fo", 6)).contains("food"));
        assertEquals("#Dump", lines(completions.complete("#", 6)).getFirst());
        assertEquals("#Dump", lines(completions.complete("#du", 6)).getFirst());
        assertFalse(lines(completions.complete("-#d", 6)).contains("-#Dump"));
        assertTrue(lines(completions.complete("-lea", 6)).contains("-leaves"));
        assertTrue(lines(completions.complete("spruce -le", 6)).contains("spruce -leaves"));
        assertTrue(lines(completions.complete("sand, gra", 6)).contains("sand, gravel"));
        assertTrue(lines(completions.complete("spruce_pl", 6)).contains("spruce_planks"));
        assertEquals(List.of(), completions.complete("", 6));
        assertEquals(List.of(), completions.complete("*", 6));
        assertTrue(completions.complete("s", 4).size() <= 4);
        for (RuleCompletions.Completion completion : completions.complete("s", 20)) {
            assertTrue(rule(completion.line()).isRule(), completion.line());
            assertEquals(accepted(completion.line()).size(), completion.matches(), completion.line());
        }
    }

    private static List<String> lines(List<RuleCompletions.Completion> completions) {
        return completions.stream().map(RuleCompletions.Completion::line).toList();
    }
}
