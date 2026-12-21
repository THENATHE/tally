package com.thenathe.tally.rules;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Every item by the words of its id and English name, and every item tag. Built once per data pack load, so a rule
 * is looked up instead of compared with every item in the game.
 *
 * @param <T> what stands for an item: the game's Item, or a plain string in tests
 */
public final class ItemVocabulary<T> {
    /** An item's id, split into words, and the words of its name. */
    public record Entry<T>(T item, String namespace, String path, List<String> idWords, List<String> nameWords) {
        public boolean hasWord(String word) {
            return idWords.stream().anyMatch(own -> Words.same(own, word)) || nameWords.stream().anyMatch(own -> Words.same(own, word));
        }
    }

    private final Map<T, Entry<T>> entries;
    private final Map<String, Entry<T>> entriesById = new HashMap<>();
    private final Map<String, Set<T>> itemsByWordForm = new HashMap<>();
    private final Map<String, Set<T>> tags;

    private ItemVocabulary(Map<T, Entry<T>> entries, Map<String, Set<T>> tags) {
        this.entries = entries;
        this.tags = tags;
        for (Entry<T> entry : entries.values()) {
            entriesById.put(entry.namespace() + ":" + entry.path(), entry);
            Set<String> words = new LinkedHashSet<>(entry.idWords());
            words.addAll(entry.nameWords());
            for (String word : words) {
                for (String form : Words.forms(word)) {
                    itemsByWordForm.computeIfAbsent(form, unused -> new LinkedHashSet<>()).add(entry.item());
                }
            }
        }
    }

    public Set<T> all() {
        return Collections.unmodifiableSet(entries.keySet());
    }

    public Collection<Entry<T>> entries() {
        return entries.values();
    }

    public Entry<T> entry(T item) {
        return entries.get(item);
    }

    /** The item with this id, or null. */
    public Entry<T> byId(String namespace, String path) {
        return entriesById.get(namespace + ":" + path);
    }

    /** Items whose id or name has this word, plurals aside. */
    public Set<T> withWord(String word) {
        Set<T> found = new LinkedHashSet<>();
        for (String form : Words.forms(word)) {
            found.addAll(itemsByWordForm.getOrDefault(form, Set.of()));
        }
        return found;
    }

    /**
     * The items of a tag. Without a namespace, Minecraft's own tag comes first, then the common {@code c} tag, then
     * a tag of that name from any other mod. Empty when there is no such tag or it has no items.
     */
    public Set<T> tagged(String tag) {
        if (tag.contains(":")) {
            return tags.getOrDefault(tag, Set.of());
        }
        for (String namespace : List.of("minecraft", "c")) {
            Set<T> items = tags.getOrDefault(namespace + ":" + tag, Set.of());
            if (!items.isEmpty()) {
                return items;
            }
        }
        for (Map.Entry<String, Set<T>> candidate : tags.entrySet()) {
            if (candidate.getKey().endsWith(":" + tag) && !candidate.getValue().isEmpty()) {
                return candidate.getValue();
            }
        }
        return Set.of();
    }

    /** Tag ids in alphabetical order. */
    public Set<String> tagIds() {
        return Collections.unmodifiableSet(tags.keySet());
    }

    public static <T> Builder<T> builder() {
        return new Builder<>();
    }

    public static final class Builder<T> {
        private final Map<T, Entry<T>> entries = new LinkedHashMap<>();
        private final Map<String, Set<T>> tags = new TreeMap<>();

        public Builder<T> item(T item, String namespace, String path, String englishName) {
            entries.put(item, new Entry<>(item, namespace, path, Words.split(path), Words.split(englishName)));
            return this;
        }

        public Builder<T> tag(String id, Collection<T> items) {
            List<T> known = new ArrayList<>(items);
            known.retainAll(entries.keySet());
            if (!known.isEmpty()) {
                tags.put(id, Collections.unmodifiableSet(new LinkedHashSet<>(known)));
            }
            return this;
        }

        public ItemVocabulary<T> build() {
            return new ItemVocabulary<>(Collections.unmodifiableMap(entries), tags);
        }
    }
}
