package com.thenathe.tally.rules;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * Every item by the words of its id and English name, and every item tag. Built once per data pack load, so a rule
 * is looked up instead of compared with every item in the game.
 *
 * <p>Sets of items are bits by {@link #item(int) position}, shared and never to be changed by whoever asks. Combining
 * them costs next to nothing even for all items, which matters because a sign can hold hundreds of rules.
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

    private static final BitSet NO_ITEMS = new BitSet();

    private final Map<T, Entry<T>> entries;
    private final List<Entry<T>> entriesByPosition;
    private final Map<String, Integer> positionsById = new HashMap<>();
    private final BitSet all = new BitSet();
    private final Map<String, BitSet> itemsByWordForm = new HashMap<>();
    private final Map<String, BitSet> tags = new TreeMap<>();
    private final Map<String, BitSet> tagsByPath = new HashMap<>();

    private ItemVocabulary(Map<T, Entry<T>> entries, Map<String, Set<T>> tags) {
        this.entries = entries;
        this.entriesByPosition = List.copyOf(entries.values());
        Map<T, Integer> positions = new HashMap<>();
        for (int position = 0; position < entriesByPosition.size(); position++) {
            Entry<T> entry = entriesByPosition.get(position);
            positions.put(entry.item(), position);
            positionsById.put(entry.namespace() + ":" + entry.path(), position);
            Set<String> words = new LinkedHashSet<>(entry.idWords());
            words.addAll(entry.nameWords());
            for (String word : words) {
                for (String form : Words.forms(word)) {
                    itemsByWordForm.computeIfAbsent(form, unused -> new BitSet()).set(position);
                }
            }
        }
        all.set(0, entriesByPosition.size());
        tags.forEach((id, items) -> {
            BitSet tagged = new BitSet();
            items.forEach(item -> tagged.set(positions.get(item)));
            this.tags.put(id, tagged);
        });
        for (String namespace : List.of("minecraft:", "c:", "")) {
            this.tags.forEach((id, tagged) -> {
                if (id.startsWith(namespace)) {
                    tagsByPath.putIfAbsent(id.substring(id.indexOf(':') + 1), tagged);
                }
            });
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

    BitSet allItems() {
        return all;
    }

    Entry<T> item(int position) {
        return entriesByPosition.get(position);
    }

    Set<T> itemsAt(BitSet positions) {
        Set<T> items = new LinkedHashSet<>();
        positions.stream().forEach(position -> items.add(item(position).item()));
        return items;
    }

    /** The position of the item with this id, or -1. */
    int byId(String id) {
        return positionsById.getOrDefault(id, -1);
    }

    /** Whether any item or item tag has an id that starts like this. */
    public boolean hasNamespace(String namespace) {
        return positionsById.keySet().stream().anyMatch(id -> id.startsWith(namespace + ":")) || tags.keySet().stream().anyMatch(id -> id.startsWith(namespace + ":"));
    }

    /** Items whose id or name has this word, plurals aside. */
    BitSet withWord(String word) {
        Set<String> forms = Words.forms(word);
        if (forms.size() == 1) {
            return itemsByWordForm.getOrDefault(word, NO_ITEMS);
        }
        BitSet found = new BitSet();
        forms.forEach(form -> found.or(itemsByWordForm.getOrDefault(form, NO_ITEMS)));
        return found;
    }

    /** Items whose id, without its namespace, looks like this. */
    BitSet withPath(Pattern pattern) {
        BitSet found = new BitSet();
        for (int position = 0; position < entriesByPosition.size(); position++) {
            found.set(position, pattern.matcher(item(position).path()).matches());
        }
        return found;
    }

    /**
     * The items of a tag. Without a namespace, Minecraft's own tag comes first, then the common {@code c} tag, then
     * a tag of that name from any other mod. Empty when there is no such tag or it has no items.
     */
    BitSet tagged(String tag) {
        return (tag.contains(":") ? tags : tagsByPath).getOrDefault(tag, NO_ITEMS);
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
