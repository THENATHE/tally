package com.thenathe.tally.rules;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;

/** The game's real items as strings, with the few tags the tests need written out by id pattern. */
final class GameItems {
    static final ItemVocabulary<String> VOCABULARY = load();

    private GameItems() {
    }

    private static ItemVocabulary<String> load() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        ItemVocabulary.Builder<String> builder = ItemVocabulary.builder();
        List<String> ids = new ArrayList<>();
        JsonObject names = englishNames();
        for (var item : BuiltInRegistries.ITEM) {
            Identifier id = BuiltInRegistries.ITEM.getKey(item);
            String key = item.getDescriptionId();
            builder.item(id.getPath(), id.getNamespace(), id.getPath(), names.has(key) ? names.get(key).getAsString() : "");
            ids.add(id.getPath());
        }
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
