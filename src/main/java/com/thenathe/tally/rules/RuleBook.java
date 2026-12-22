package com.thenathe.tally.rules;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * The rule language for the game's items as they are now: rebuilt whenever tags or the alias table change. Signs
 * with the same text share one compiled rule.
 */
public final class RuleBook {
    private static final int REMEMBERED_RULES = 1024;
    private static final JsonObject ENGLISH_NAMES = readEnglishNames();

    private final RuleCompiler<Item> compiler;
    private final Map<List<String>, ChestRule<Item>> rules = new LinkedHashMap<>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<List<String>, ChestRule<Item>> eldest) {
            return size() > REMEMBERED_RULES;
        }
    };

    public RuleBook(Map<String, List<String>> aliases, Collection<String> ignoredWords, Groups groups) {
        this.compiler = new RuleCompiler<>(readRegistry(), aliases, new LinkedHashSet<>(ignoredWords), groups);
    }

    public RuleCompiler<Item> compiler() {
        return compiler;
    }

    public ChestRule<Item> rule(List<String> lines) {
        return rules.computeIfAbsent(List.copyOf(lines), compiler::compile);
    }

    private static ItemVocabulary<Item> readRegistry() {
        ItemVocabulary.Builder<Item> builder = ItemVocabulary.builder();
        for (Item item : BuiltInRegistries.ITEM) {
            if (item != Items.AIR) {
                Identifier id = BuiltInRegistries.ITEM.getKey(item);
                String nameKey = item.getDescriptionId();
                String name = ENGLISH_NAMES.has(nameKey) ? ENGLISH_NAMES.get(nameKey).getAsString() : "";
                builder.item(item, id.getNamespace(), id.getPath(), name);
            }
        }
        BuiltInRegistries.ITEM.getTags().forEach(tag ->
                builder.tag(tag.key().location().toString(), tag.stream().map(Holder::value).toList()));
        // What no tag says, for the built-in groups.
        builder.tag("tally:is/block", itemsThat(item -> item instanceof BlockItem));
        builder.tag("tally:is/edible", itemsThat(item -> item.components().has(DataComponents.FOOD)));
        return builder.build();
    }

    private static List<Item> itemsThat(Predicate<Item> condition) {
        return BuiltInRegistries.ITEM.stream().filter(condition).toList();
    }

    /**
     * Minecraft's own English names, read from its files instead of the active language: a dedicated server and a
     * client in any language then agree on what a sign means.
     */
    private static JsonObject readEnglishNames() {
        try (Reader reader = new InputStreamReader(Language.class.getResourceAsStream("/assets/minecraft/lang/en_us.json"), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException exception) {
            throw new IllegalStateException("Minecraft's English names are missing", exception);
        }
    }
}
