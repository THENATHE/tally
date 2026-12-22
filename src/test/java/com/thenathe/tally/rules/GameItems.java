package com.thenathe.tally.rules;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalItemTags;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Items;

/** The game's real items as strings, once with a few tags written out by id pattern and once with all the real ones. */
final class GameItems {
    static final ItemVocabulary<String> VOCABULARY = load();
    static final ItemVocabulary<String> WITH_REAL_TAGS = withRealTags();

    private GameItems() {
    }

    private static List<String> addItems(ItemVocabulary.Builder<String> builder) {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        List<String> ids = new ArrayList<>();
        JsonObject names = englishNames();
        for (var item : BuiltInRegistries.ITEM) {
            Identifier id = BuiltInRegistries.ITEM.getKey(item);
            String key = item.getDescriptionId();
            builder.item(id.getPath(), id.getNamespace(), id.getPath(), names.has(key) ? names.get(key).getAsString() : "");
            ids.add(id.getPath());
        }
        return ids;
    }

    /** What a server knows: every item tag of the game and of Fabric API, and items of a mod that has none. */
    private static ItemVocabulary<String> withRealTags() {
        ItemVocabulary.Builder<String> builder = ItemVocabulary.builder();
        addItems(builder);
        for (String modded : List.of("spruce_table", "red_sandstone_pillar", "marble_bricks", "spruce_leaves_pile")) {
            builder.item("mod:" + modded, "mod", modded, "");
        }
        Map<String, List<String>> written = new TreeMap<>();
        for (Class<?> origin : List.of(Items.class, ConventionalItemTags.class)) {
            readTags(Path.of(URI.create(origin.getProtectionDomain().getCodeSource().getLocation().toString())), written);
        }
        written.keySet().forEach(tag -> builder.tag(tag, resolve(tag, written)));
        builder.tag("tally:is/block", BuiltInRegistries.ITEM.stream().filter(BlockItem.class::isInstance)
                .map(item -> BuiltInRegistries.ITEM.getKey(item).getPath()).toList());
        builder.tag("tally:is/edible", List.of("bread", "cod_bucket"));
        return builder.build();
    }

    private static void readTags(Path jar, Map<String, List<String>> tags) {
        Pattern file = Pattern.compile("data/([^/]+)/tags/item/(.+)\\.json");
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            for (ZipEntry entry : Collections.list(zip.entries())) {
                Matcher name = file.matcher(entry.getName());
                if (name.matches()) {
                    try (Reader reader = new InputStreamReader(zip.getInputStream(entry), StandardCharsets.UTF_8)) {
                        List<String> values = tags.computeIfAbsent(name.group(1) + ":" + name.group(2), unused -> new ArrayList<>());
                        JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("values").forEach(value ->
                                values.add(value.isJsonObject() ? value.getAsJsonObject().get("id").getAsString() : value.getAsString()));
                    }
                }
            }
        } catch (IOException exception) {
            throw new RuntimeException(exception);
        }
    }

    private static Set<String> resolve(String tag, Map<String, List<String>> written) {
        Set<String> items = new LinkedHashSet<>();
        for (String value : written.getOrDefault(tag, List.of())) {
            if (value.startsWith("#")) {
                items.addAll(resolve(value.substring(1), written));
            } else {
                items.add(value.replace("minecraft:", ""));
            }
        }
        return items;
    }

    private static ItemVocabulary<String> load() {
        ItemVocabulary.Builder<String> builder = ItemVocabulary.builder();
        List<String> ids = addItems(builder);
        Map<String, String> tagPatterns = new LinkedHashMap<>();
        tagPatterns.put("minecraft:logs", ".*_(log|wood|stem|hyphae)|(stripped_)?bamboo_block");
        tagPatterns.put("minecraft:planks", ".*_planks");
        tagPatterns.put("minecraft:spruce_logs", "(stripped_)?spruce_(log|wood)");
        tagPatterns.put("minecraft:wool", ".*_wool");
        tagPatterns.put("minecraft:small_flowers", ".*_tulip|dandelion|poppy|blue_orchid|allium|azure_bluet|oxeye_daisy|cornflower|lily_of_the_valley|wither_rose|torchflower");
        tagPatterns.put("c:edible", "apple|golden_apple|bread|cooked_.*|cookie|carrot|potato|baked_potato|melon_slice|sweet_berries|honey_bottle");
        tagPatterns.put("c:root_vegetables", "carrot|potato|beetroot");
        tagPatterns.put("c:ores", ".*_ore|ancient_debris");
        tagPatterns.put("c:foods", "apple|golden_apple|bread|cooked_.*|cookie|carrot|potato|baked_potato");
        tagPatterns.put("c:tools", ".*_(pickaxe|axe|shovel|hoe)");
        tagPatterns.forEach((tag, pattern) -> builder.tag(tag, ids.stream().filter(id -> id.matches(pattern)).toList()));
        return builder.build();
    }

    private static JsonObject englishNames() {
        try (Reader reader = new InputStreamReader(Language.class.getResourceAsStream("/assets/minecraft/lang/en_us.json"), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException exception) {
            throw new RuntimeException(exception);
        }
    }
}
