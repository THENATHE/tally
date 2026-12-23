package com.thenathe.tally.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.tally.config.TallyConfig;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** Metals and gems, names made of two groups, and farms, with the game's real items and tags. */
class MaterialsAndFarmsTest {
    private static final String GEAR = "(pickaxe|axe|shovel|hoe|sword|spear|helmet|chestplate|leggings|boots|horse_armor|nautilus_armor)";
    /** What items are kept as when there are many of them. */
    private static final Map<String, String> BLOCKS = Map.ofEntries(Map.entry("iron_ingot", "iron_block"), Map.entry("gold_ingot", "gold_block"),
            Map.entry("copper_ingot", "copper_block"), Map.entry("emerald", "emerald_block"), Map.entry("coal", "coal_block"),
            Map.entry("redstone", "redstone_block"), Map.entry("bone_meal", "bone_block"), Map.entry("slime_ball", "slime_block"),
            Map.entry("wheat", "hay_block"), Map.entry("dried_kelp", "dried_kelp_block"), Map.entry("honeycomb", "honeycomb_block"),
            Map.entry("honey_bottle", "honey_block"), Map.entry("resin_clump", "resin_block"), Map.entry("nether_wart", "nether_wart_block"),
            Map.entry("glowstone_dust", "glowstone"), Map.entry("amethyst_shard", "amethyst_block"), Map.entry("snowball", "snow_block"),
            Map.entry("clay_ball", "clay"), Map.entry("melon_slice", "melon"), Map.entry("magma_cream", "magma_block"),
            Map.entry("prismarine_shard", "prismarine"), Map.entry("quartz", "quartz_block"), Map.entry("bamboo", "bamboo_block"));

    private static RuleCompiler<String> compiler(TallyConfig settings) {
        return new RuleCompiler<>(GameItems.WITH_REAL_TAGS, settings.aliases, new HashSet<>(settings.ignoredWords), Groups.builtIn(settings.ownAliases()));
    }

    private static final RuleCompiler<String> COMPILER = compiler(new TallyConfig());

    private static ChestRule<String> rule(String... lines) {
        return COMPILER.compile(List.of(lines));
    }

    private static Set<String> accepted(String... lines) {
        return new TreeSet<>(rule(lines).accepted().keySet());
    }

    private static Set<String> idsLike(String pattern) {
        return GameItems.WITH_REAL_TAGS.all().stream().filter(id -> id.matches(pattern)).collect(Collectors.toCollection(TreeSet::new));
    }

    private static Set<String> both(String first, String second) {
        Set<String> common = accepted(first);
        common.retainAll(accepted(second));
        return common;
    }

    @Test
    void aMetalIsEverythingOfIt() {
        assertEquals(idsLike("(deepslate_)?iron_ore|raw_iron(_block)?|iron_(nugget|ingot|block|bars|chain|door|trapdoor|" + GEAR + ")"), accepted("#iron"));
        assertEquals(idsLike("(deepslate_|nether_)?gold_ore|raw_gold(_block)?|gold_(nugget|ingot|block)|(enchanted_)?golden_apple|golden_carrot"
                + "|golden_dandelion|golden_" + GEAR), accepted("#gold"));
        assertEquals(idsLike("(deepslate_)?diamond_ore|diamond|diamond_block|diamond_" + GEAR), accepted("#diamond"));
        assertEquals(idsLike("ancient_debris|netherite_(scrap|ingot|block|upgrade_smithing_template|" + GEAR + ")"), accepted("#netherite"));
        assertEquals(Set.of("emerald", "emerald_block", "emerald_ore", "deepslate_emerald_ore"), accepted("#emerald"));
        assertEquals(Set.of("lapis_lazuli", "lapis_block", "lapis_ore", "deepslate_lapis_ore"), accepted("#lapis"));
        assertEquals(Set.of("coal", "charcoal", "coal_block", "coal_ore", "deepslate_coal_ore"), accepted("#coal"));
        assertEquals(accepted("#gold"), accepted("#golden"));
        for (String other : List.of("iron_golem_spawn_egg", "gilded_blackstone", "light_weighted_pressure_plate", "bell", "chainmail_boots")) {
            assertFalse(accepted("#iron", "#gold").contains(other), other);
        }
    }

    @Test
    void aMetalHasParts() {
        assertEquals(Set.of("iron_ore", "deepslate_iron_ore", "raw_iron"), accepted("#iron_ore"));
        assertEquals(Set.of("gold_ore", "deepslate_gold_ore", "nether_gold_ore", "raw_gold"), accepted("#gold_ores"));
        assertEquals(Set.of("nether_quartz_ore"), accepted("#quartz_ore"));
        assertEquals(Set.of("ancient_debris"), accepted("#netherite_ore"));
        assertEquals(Set.of("iron_block", "raw_iron_block"), accepted("#iron_blocks"));
        assertEquals(Set.of("gold_block", "raw_gold_block"), accepted("#gold_block"));
        assertEquals(Set.of("diamond_block"), accepted("#diamond_blocks"));
        assertEquals(Set.of("gold_ingot"), accepted("#gold_ingots"));
        assertEquals(Set.of("iron_nugget"), accepted("#iron_nuggets"));
        assertEquals(Set.of("raw_iron"), accepted("#raw_iron"));
        Map<String, String> names = Map.of("iron", "iron", "gold", "golden", "diamond", "diamond", "netherite", "netherite", "copper", "copper");
        names.forEach((metal, id) -> {
            assertEquals(idsLike(id + "_(pickaxe|axe|shovel|hoe|sword|spear)"), accepted("#" + metal + "_tools"), metal);
            assertEquals(idsLike(id + "_(sword|spear)"), accepted("#" + metal + "_weapons"), metal);
            assertEquals(idsLike(id + "_(helmet|chestplate|leggings|boots|horse_armor|nautilus_armor)"), accepted("#" + metal + "_armor"), metal);
        });
        assertEquals(both("#iron", "#armor"), accepted("#iron_armor"));
        assertEquals(accepted("#iron #armor"), accepted("#iron_armor"));
    }

    /** Both were groups of their own before the metals came, and stay what they are. */
    @Test
    void redstoneAndCopperKeepTheirGroups() {
        assertTrue(accepted("#redstone").containsAll(Set.of("repeater", "piston", "redstone")));
        assertEquals(Set.of("redstone", "redstone_block", "redstone_ore", "deepslate_redstone_ore"), accepted("#redstone_material"));
        assertEquals(Set.of("redstone_ore", "deepslate_redstone_ore"), accepted("#redstone_ore"));
        assertEquals(Set.of("redstone_block"), accepted("#redstone_block"));
        assertEquals(Set.of("redstone"), accepted("#redstone_dust"));
        assertFalse(accepted("#copper").contains("copper_ingot"));
        assertEquals(Set.of("copper_ingot"), accepted("#copper_ingots"));
        assertEquals(Set.of("copper_ore", "deepslate_copper_ore", "raw_copper"), accepted("#copper_ore"));
        assertEquals(8, accepted("#copper_doors").size());
    }

    @Test
    void twoNamesMakeOne() {
        assertEquals(Set.of("spruce_stairs"), accepted("#spruce_stairs"));
        assertEquals(Set.of("oak_stairs"), accepted("#oak_stairs"));
        assertEquals(Set.of("dark_oak_stairs"), accepted("#dark_oak_stairs"));
        assertEquals(idsLike("(cut_|smooth_)?red_sandstone_slab"), accepted("#red_sandstone_slabs"));
        assertEquals(Set.of("blue_wool"), accepted("#blue_wool"));
        assertEquals(Set.of("light_blue_wool"), accepted("#light_blue_wool"));
        assertEquals(Set.of("light_blue_stained_glass_pane"), accepted("#light_blue_stained_glass_panes"));
        assertEquals(Set.of("light_blue_stained_glass_pane"), accepted("#light_blue_panes"));
        assertEquals(idsLike("deepslate_.*_ore"), accepted("#deepslate_ores"));
        assertEquals(idsLike("wooden_.*"), accepted("#wooden_tools"));
        // Leaves aren't in the groups of woods, and "oak leaves" as words are those of dark oak too.
        assertEquals(Set.of("oak_leaves"), accepted("#oak_leaves"));
        assertEquals(Set.of("iron_horse_armor"), accepted("#iron_horse_armor"));
        assertEquals(Set.of("red_nether_bricks"), accepted("#red_nether_bricks"));
        for (String nothing : List.of("#blank_farm", "#iron_blorp", "#spruce_stiars", "#iron_junk", "#iron_leaves", "#_", "#a_b_c_d_e_f_g_h")) {
            assertFalse(rule(nothing).isRule(), nothing);
        }
        for (String own : List.of("#spruce_logs", "#stone_bricks", "#small_flowers", "#wooden_doors")) {
            assertEquals(accepted("#minecraft:" + own.substring(1)), accepted(own), "a tag of that name comes first");
        }
    }

    @Test
    void groupsAreLeftOutWhereverTheyAreWritten() {
        Set<String> withoutArmor = accepted("#iron");
        withoutArmor.removeAll(accepted("#armor"));
        assertEquals(17, withoutArmor.size());
        assertTrue(withoutArmor.containsAll(Set.of("iron_pickaxe", "iron_ingot", "iron_door")));
        for (String[] sign : new String[][] {{"#iron -#armor"}, {"#iron, -#armor"}, {"-#armor, #iron"}, {"#iron", "-#armor"}, {"-#armor", "#iron"},
                {"#iron", "", "", "", "", "", "", "-#armor"}, {"#iron -#iron_armor"}, {"#iron", "-#iron_armor"}, {"#iron", "-#iron armor"},
                {"#iron", "!#armor"}, {"#iron - #armor"}, {"#iron -#c:armors"}, {"#iron -#armor -#planks"}, {"#iron", "-#armor", "-#planks"}}) {
            assertEquals(withoutArmor, accepted(sign), List.of(sign).toString());
            assertEquals(new Specificity(Specificity.Tier.MATCHING, 17), rule(sign).specificityOf("iron_ingot"), List.of(sign).toString());
        }
        assertEquals(11, accepted("#iron -#tools -#armor").size());
        assertEquals(accepted("#iron -#tools -#armor"), accepted("#iron", "-#tools", "-#armor"));
        assertEquals(both("#spruce", "-#planks"), accepted("#spruce", "-#minecraft:planks"));
        assertFalse(accepted("#spruce", "-#minecraft:planks").contains("spruce_planks"));
        assertFalse(accepted("#iron", "-#iron_tools").contains("iron_hoe"));
        assertEquals(List.of(LineStatus.UNDERSTOOD, LineStatus.UNDERSTOOD), rule("#iron", "-#planks").statuses());
        // Within a rule the mark counts for that rule, at its start for the whole chest.
        assertTrue(accepted("#iron -#armor", "#diamond").contains("diamond_helmet"));
        assertFalse(accepted("#iron", "-#armor", "#diamond").contains("diamond_helmet"));
        assertEquals(accepted("#iron -#armor, #diamond"), accepted("#iron -#armor", "#diamond"));
    }

    @Test
    void aFarmIsWhatItGives() {
        assertEquals(Set.of("iron_ingot", "poppy", "iron_block"), accepted("#iron_farm"));
        assertEquals(accepted("#iron_farm"), accepted("#iron farm"));
        assertEquals(accepted("#iron_farm"), accepted("#Iron Farms"));
        assertEquals(Set.of("gold_nugget", "gold_ingot", "gold_block", "rotten_flesh", "golden_sword", "golden_spear"), accepted("#gold_farm"));
        assertTrue(accepted("#mob_farm").containsAll(Set.of("bone", "arrow", "string", "spider_eye", "gunpowder", "rotten_flesh", "bone_block")));
        assertEquals(Set.of("oak_log", "oak_wood", "stripped_oak_log", "stripped_oak_wood", "oak_leaves", "oak_sapling", "stick", "apple"), accepted("#oak_farm"));
        assertTrue(rule("#iron_farm").specificityOf("iron_ingot").compareTo(rule("#iron").specificityOf("iron_ingot")) > 0);
        assertFalse(rule("iron farm").isRule(), "a label without a # stays a label");
    }

    @Test
    void farmsTakeTheirProductsAsBlocksToo() {
        for (String farm : Groups.builtIn(Set.of()).sections().get("Farms").keySet()) {
            assertTrue(farm.endsWith(" farm"), farm);
            Set<String> items = accepted("#" + farm);
            // A fishing rod brings a single bamboo now and then, which nobody makes blocks of.
            if (!farm.equals("fishing farm")) {
                BLOCKS.forEach((product, block) -> assertTrue(!items.contains(product) || items.contains(block), farm + ": " + block));
            }
        }
    }

    @Test
    void theOwnerCanAddToAFarm() {
        TallyConfig settings = new TallyConfig();
        settings.aliases.put("iron_farm", List.of("#iron_farm", "=iron_nugget"));
        settings.aliases.put("scrap", List.of("#iron_tools", "-#iron_weapons"));
        RuleCompiler<String> changed = compiler(settings);
        assertEquals(Set.of("iron_ingot", "poppy", "iron_block", "iron_nugget"), changed.compile(List.of("#iron_farm")).accepted().keySet());
        assertEquals(Set.of("iron_ingot", "poppy", "iron_block", "iron_nugget"), changed.compile(List.of("#iron farm")).accepted().keySet());
        assertEquals(idsLike("iron_(pickaxe|axe|shovel|hoe)"), new TreeSet<>(changed.compile(List.of("#scrap")).accepted().keySet()));
    }
}
