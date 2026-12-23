package com.thenathe.tally.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.thenathe.tally.config.TallyConfig;
import com.thenathe.tally.rules.Specificity.Tier;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** The built-in groups, with the game's real items and tags. */
class GroupsTest {
    private static final List<String> WOODS = List.of("oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "pale_oak", "mangrove", "cherry",
            "poplar", "bamboo", "crimson", "warped");
    private static final String WOODEN_THINGS = "(planks|log|wood|stem|hyphae|block|mosaic|slab|mosaic_slab|stairs|mosaic_stairs|fence|fence_gate|door"
            + "|trapdoor|button|pressure_plate|sign|hanging_sign|shelf|boat|chest_boat|raft|chest_raft|table)";
    private static final List<String> COLORS = List.of("white", "light_gray", "gray", "black", "brown", "red", "orange", "yellow", "lime", "green",
            "cyan", "light_blue", "blue", "purple", "magenta", "pink");
    private static final String DYED_THINGS = "(wool|wool_stairs|wool_slab|carpet|terracotta|glazed_terracotta|concrete|concrete_stairs|concrete_slab"
            + "|concrete_powder|stained_glass|stained_glass_pane|shulker_box|bed|banner|candle|cushion|bundle|harness|dye)";
    private static final RuleCompiler<String> COMPILER = compiler(new TallyConfig());

    private static RuleCompiler<String> compiler(TallyConfig settings) {
        return new RuleCompiler<>(GameItems.WITH_REAL_TAGS, settings.aliases, new HashSet<>(settings.ignoredWords), Groups.builtIn(settings.ownAliases()));
    }

    private static RuleCompiler<String> withAlias(String name, String... rules) {
        TallyConfig settings = new TallyConfig();
        settings.aliases.put(name, List.of(rules));
        return compiler(settings);
    }

    private static Set<String> accepted(RuleCompiler<String> compiler, String... lines) {
        return new TreeSet<>(compiler.compile(List.of(lines)).accepted().keySet());
    }

    private static Set<String> accepted(String... lines) {
        return accepted(COMPILER, lines);
    }

    private static Set<String> idsLike(String pattern) {
        return GameItems.WITH_REAL_TAGS.all().stream().filter(id -> id.replace("mod:", "").matches(pattern)).collect(Collectors.toCollection(TreeSet::new));
    }

    private static List<String> lines(List<RuleCompletions.Completion> completions) {
        return completions.stream().map(RuleCompletions.Completion::line).toList();
    }

    private static List<String> allNames() {
        List<String> names = new ArrayList<>();
        Groups.builtIn(Set.of()).byName().forEach((name, group) -> {
            names.add(name);
            names.addAll(group.also());
        });
        return names;
    }

    @Test
    void everyGroupIsUsable() {
        assertEquals(Map.of(), COMPILER.groupRulesNotUnderstood());
        List<String> names = allNames();
        assertEquals(names.size(), Set.copyOf(names).size(), "a name is used twice");
        for (String name : names) {
            Set<String> items = accepted("#tally:" + name);
            assertFalse(items.isEmpty(), name);
            assertEquals(items, accepted("#" + name), name);
            assertEquals(items, accepted("#" + name.replace(' ', '_')), name);
            assertFalse(COMPILER.builtInGroup(name).about().isBlank(), name);
            assertEquals(name, String.join(" ", Words.split(name)), "a sign could never match it");
        }
    }

    @Test
    void aWoodIsWhatIsMadeOfIt() {
        for (String wood : WOODS) {
            Set<String> expected = idsLike("(stripped_)?" + wood + "_" + WOODEN_THINGS);
            if (wood.equals("oak")) {
                expected.add("petrified_oak_slab");
            } else if (wood.equals("bamboo")) {
                expected.add("bamboo");
            }
            assertEquals(expected, accepted("#" + wood), wood);
        }
        assertTrue(accepted("#spruce").containsAll(Set.of("spruce_log", "spruce_boat", "spruce_hanging_sign", "mod:spruce_table")));
        assertTrue(accepted("#wooden").containsAll(accepted("#dark oak")));
    }

    @Test
    void aColorIsWhatIsDyedInIt() {
        for (String color : COLORS) {
            assertEquals(idsLike(color + "_" + DYED_THINGS), accepted("#" + color), color);
            assertEquals(20, accepted("#" + color).size(), color);
        }
        assertEquals(accepted("#light gray"), accepted("#light grey"));
        assertEquals(COLORS.size() * 20, accepted("#colors").size());
    }

    @Test
    void stonesWithAlikeNamesStayApart() {
        assertEquals(idsLike("((infested|mossy|cracked|chiseled|smooth)_)*stone(_bricks?)?(_(slab|stairs|wall|button|pressure_plate))?"), accepted("#stone"));
        assertEquals(idsLike("(infested_|mossy_)?cobblestone(_(slab|stairs|wall))?"), accepted("#cobblestone"));
        assertEquals(idsLike(".*deepslate.*(?<!_ore)"), accepted("#deepslate"));
        assertEquals(idsLike(".*blackstone.*"), accepted("#blackstone"));
        assertEquals(idsLike("end_stone.*"), accepted("#end stone"));
        assertEquals(idsLike("((cut|chiseled|smooth)_)?sandstone.*"), accepted("#sandstone"));
        assertEquals(idsLike("((cut|chiseled|smooth)_)?red_sandstone.*"), accepted("#red sandstone"));
        assertEquals(idsLike("bricks?|brick_.*"), accepted("#clay bricks"));
        assertEquals(idsLike("mud_brick.*"), accepted("#mud bricks"));
        assertEquals(idsLike(".*nether_brick.*"), accepted("#nether bricks"));
        assertTrue(accepted("#bricks").containsAll(Set.of("brick", "stone_brick_slab", "mod:marble_bricks")));

        Set<String> copper = accepted("#copper");
        assertTrue(copper.containsAll(Set.of("copper_block", "waxed_oxidized_cut_copper_stairs", "exposed_copper_bulb", "lightning_rod", "copper_door")));
        for (String other : List.of("copper_ore", "raw_copper_block", "copper_ingot", "copper_golem_spawn_egg", "copper_sword")) {
            assertFalse(copper.contains(other), other);
        }
    }

    @Test
    void aGroupThatSharesItsNameWithATagHoldsAllOfIt() {
        RuleCompiler<String> onlyTags = new RuleCompiler<>(GameItems.WITH_REAL_TAGS, Map.of(), Set.of());
        for (String tag : GameItems.WITH_REAL_TAGS.tagIds()) {
            String name = "#" + tag.substring(tag.indexOf(':') + 1);
            assertTrue(accepted(name).containsAll(accepted(onlyTags, name)), name);
            for (String singular : Words.forms(name)) {
                Set<String> before = accepted(onlyTags, singular);
                // The two that changed their meaning with the groups: made of it, instead of every kind of it.
                assertTrue(accepted(singular).containsAll(before) || Set.of("#stone", "#cobblestone").contains(singular), singular);
            }
        }
        for (String same : List.of("#planks", "#logs", "#stairs", "#slabs", "#wool", "#tools", "#rails", "#seeds", "#spruce_logs", "#meat", "#c:foods/berry")) {
            assertEquals(accepted(onlyTags, same), accepted(same), same);
        }
    }

    @Test
    void aNamespaceSaysWhichIsMeant() {
        assertEquals(8, accepted("#minecraft:copper").size());
        assertEquals(accepted("#copper"), accepted("#tally:copper"));
        assertEquals(Set.of("brick", "nether_brick", "resin_brick"), accepted("#c:bricks"));
        assertEquals(LineStatus.NOT_UNDERSTOOD, COMPILER.compile(List.of("#minecraft:spruce")).statuses().getFirst());
    }

    @Test
    void namesWorkInSingularAndPluralAndWithSpaces() {
        assertEquals(accepted("#stairs"), accepted("#stair"));
        assertEquals(accepted("#mob drops"), accepted("#Mob Drop"));
        assertEquals(accepted("#nether_bricks"), accepted("#nether brick"));
        assertEquals(accepted("#dark_oak"), accepted("#dark oak"));
        assertEquals(accepted("#small_flowers"), accepted("#small flowers"));
        // The one pair in which they differ: made of stone, and all kinds of stone.
        assertFalse(accepted("#stone").contains("granite"));
        assertTrue(accepted("#stones").containsAll(Set.of("stone", "granite", "tuff_wall", "end_stone")));
    }

    @Test
    void groupsCombineLikeWords() {
        assertEquals(Set.of("spruce_stairs"), accepted("#spruce #stairs"));
        assertEquals(Set.of("spruce_stairs"), accepted("#spruce stairs"));
        assertEquals(Set.of("spruce_stairs"), accepted("stairs #spruce"));
        assertEquals(Set.of("dark_oak_stairs"), accepted("#dark oak stairs"));
        assertEquals(Set.of("dark_oak_door", "dark_oak_trapdoor"), accepted("#dark oak door", "#trapdoors #dark oak"));
        assertEquals(Set.of("red_wool", "red_wool_slab", "red_wool_stairs"), accepted("#red wool"));
        assertEquals(Set.of("iron_sword", "iron_spear"), accepted("#iron weapons"));
        assertEquals(accepted("#red sandstone"), accepted("#red_sandstone"));
        assertEquals(LineStatus.NOT_UNDERSTOOD, COMPILER.compile(List.of("#spruce blorp")).statuses().getFirst());
    }

    @Test
    void groupsCanBeLeftOut() {
        Set<String> withoutPlanks = accepted("#spruce");
        withoutPlanks.remove("spruce_planks");
        assertEquals(withoutPlanks, accepted("#spruce", "-#planks"));
        assertEquals(withoutPlanks, accepted("#spruce", "-planks"));
        assertEquals(withoutPlanks, accepted("#spruce -#planks"));
        assertEquals(idsLike("(oak|dark_oak|pale_oak)_planks").size() - 1, accepted("oak #planks -#dark oak").size());
        assertFalse(accepted("-#dark oak").contains("dark_oak_log"));
        assertTrue(accepted("-#dark oak").contains("oak_log"));
    }

    @Test
    void theNarrowerRuleStillWins() {
        assertEquals(Tier.EXACT, COMPILER.compile(List.of("Spruce Planks")).specificityOf("spruce_planks").tier());
        Specificity logs = COMPILER.compile(List.of("Spruce Logs")).specificityOf("spruce_log");
        Specificity spruce = COMPILER.compile(List.of("#spruce")).specificityOf("spruce_log");
        assertTrue(logs.compareTo(spruce) > 0);
        assertTrue(spruce.compareTo(COMPILER.compile(List.of("#wooden")).specificityOf("spruce_log")) > 0);
        assertNull(COMPILER.compile(List.of("#spruce")).specificityOf("spruce_leaves"));
        assertEquals(Tier.ANYTHING, COMPILER.compile(List.of("#rest")).specificityOf("dirt").tier());
        assertEquals(Tier.DUMP, COMPILER.compile(List.of("#Dump")).specificityOf("dirt").tier());
    }

    @Test
    void wordsWithoutAHashMeanWhatTheyAlwaysDid() {
        TallyConfig settings = new TallyConfig();
        RuleCompiler<String> before = new RuleCompiler<>(GameItems.WITH_REAL_TAGS, settings.aliases, new HashSet<>(settings.ignoredWords));
        Set<String> words = new TreeSet<>(allNames());
        words.addAll(settings.aliases.keySet());
        GameItems.WITH_REAL_TAGS.entries().forEach(entry -> words.addAll(entry.idWords()));
        for (String word : words) {
            for (String line : List.of(word, word + "s", "spruce " + word, "-" + word)) {
                assertEquals(before.compile(List.of(line)), COMPILER.compile(List.of(line)), line);
            }
        }
        assertEquals(accepted("lights"), accepted(before, "lights"));
        assertTrue(accepted("lights").contains("light_blue_wool"));
        assertFalse(accepted("#lights").contains("light_blue_wool"));
        assertFalse(accepted("#armor").contains("armor_stand"));
    }

    @Test
    void theOwnersAliasComesBeforeTheGroup() {
        RuleCompiler<String> replaced = withAlias("spruce", "spruce logs");
        assertEquals(Set.of("spruce_log", "stripped_spruce_log"), accepted(replaced, "#spruce"));
        assertNull(replaced.builtInGroup("spruce"));
        assertEquals(accepted("#spruce"), accepted(replaced, "#tally:spruce"));

        RuleCompiler<String> extended = withAlias("spruce", "#spruce", "spruce leaves", "-boat");
        assertTrue(accepted(extended, "#spruce").containsAll(Set.of("spruce_leaves", "spruce_door")));
        assertFalse(accepted(extended, "#spruce").contains("spruce_boat"));

        assertEquals(accepted("#logs"), accepted(withAlias("spruce_logs", "#logs"), "#spruce_logs"));
        assertEquals(Set.of("cookie"), accepted(withAlias("snacks", "cookie"), "#snack"));
    }

    @Test
    void anEmptyAliasSwitchesAGroupOff() {
        assertEquals(Set.of(), accepted(withAlias("spruce"), "#spruce"));
        assertEquals(accepted("spruce"), accepted(withAlias("spruce"), "spruce"));
        assertEquals(accepted("#minecraft:copper"), accepted(withAlias("copper", ""), "#copper"));
        assertFalse(withAlias("spruce").groupNames().get("Wood").contains("spruce"));
        // The groups it is part of keep it.
        assertEquals(accepted("#wooden"), accepted(withAlias("spruce"), "#wooden"));
        assertEquals(accepted("#spruce"), accepted(withAlias("spruce"), "#tally:spruce"));
        assertEquals(Set.of(), accepted(withAlias("grey"), "#gray"));
    }

    /** An older server's alias may say "#ores" or "#copper" and has to keep meaning the tag. */
    @Test
    void insideAnAliasATagComesFirst() {
        assertEquals(accepted("#minecraft:copper"), accepted(withAlias("mine", "#copper"), "#mine"));
        assertEquals(accepted("#tally:copper"), accepted(withAlias("mine", "#tally:copper"), "#mine"));
        assertEquals(accepted("#spruce"), accepted(withAlias("mine", "#spruce"), "mine"));
    }

    @Test
    void theClientGetsTheSameGroups() {
        Groups groups = Groups.builtIn(Set.of("snacks"));
        Gson gson = new Gson();
        assertEquals(groups, gson.fromJson(gson.toJson(groups), Groups.class));
    }

    @Test
    void groupsAreSuggestedBeforeTags() {
        RuleCompletions<String> completions = new RuleCompletions<>(COMPILER);
        assertEquals("#spruce", completions.complete("#spr", 8).getFirst().line());
        assertEquals("everything made of spruce wood", completions.complete("#spr", 8).getFirst().about());
        List<String> complete = completions.complete("#spruce", 8).stream().map(RuleCompletions.Completion::line).toList();
        assertEquals(List.of("#spruce", "#spruce_farm", "#spruce_logs", "#spruce_planks"), complete.subList(0, 4));
        assertEquals("#dark oak", completions.complete("#dark o", 8).getFirst().line());
        assertTrue(completions.complete("#iron_farm", 8).stream().noneMatch(completion -> completion.line().startsWith("#iron_farm_")));
        assertEquals("#dark_oak", completions.complete("#dar", 8).getFirst().line());
        assertEquals("#spruce stairs", completions.complete("#spruce stai", 8).getFirst().line());
        assertEquals("sand, -#red sandstone", completions.complete("sand, -#red s", 8).getFirst().line());
        assertEquals(List.of("#iron", "#iron_ore", "#iron_farm", "#iron_blocks", "#iron_tools", "#iron_weapons", "#iron_armor", "#iron_ingots"),
                lines(completions.complete("#iron", 8)));
        assertEquals(List.of("#iron_armor", "iron axe"), lines(completions.complete("#iron_a", 8)));
        assertEquals("#iron -#iron_tools", completions.complete("#iron -#iron_t", 8).getFirst().line());
        assertEquals("#light_blue_wool", completions.complete("#light_blue_w", 8).getFirst().line());
        assertTrue(lines(completions.complete("#farm", 40)).containsAll(List.of("#farming", "#iron_farm", "#wither_skeleton_farm")));
        assertEquals("#valuables", completions.complete("valu", 8).getFirst().line());
        assertEquals("#snacks", new RuleCompletions<>(withAlias("snacks", "cookie")).complete("#sna", 8).getFirst().line());
        assertTrue(completions.complete("#", 100).stream().noneMatch(completion -> completion.line().contains("is/")));
    }
}
