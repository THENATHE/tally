package com.thenathe.tally.rules;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What {@code #name} can mean besides an item tag.
 *
 * @param sections   the built-in groups by name, under the headings they are listed with
 * @param ownAliases the aliases a server's owner added or changed; they come before a built-in group of that name
 */
public record Groups(Map<String, Map<String, Group>> sections, Set<String> ownAliases) {
    /** No groups at all: {@code #name} is an item tag and nothing else, as before Tally 0.1.4. */
    public static final Groups NONE = new Groups(Map.of(), Set.of());
    private static final String FILE = "/tally/groups.json";

    /**
     * @param about what it holds, in a few words
     * @param items its rules, written like those of an alias; {@code brick_*} is an id with anything in place of the star,
     *              and {@code #tally:name} another group
     * @param also  other names for it
     */
    public record Group(String about, List<String> items, List<String> also) {
        public Group {
            about = about == null ? "" : about;
            items = items == null ? List.of() : List.copyOf(items);
            also = also == null ? List.of() : List.copyOf(also);
        }
    }

    /** Tally's own groups, on a server whose owner has these aliases. */
    public static Groups builtIn(Set<String> ownAliases) {
        try (Reader reader = new InputStreamReader(Groups.class.getResourceAsStream(FILE), StandardCharsets.UTF_8)) {
            return new Groups(new Gson().fromJson(reader, new TypeToken<Map<String, Map<String, Group>>>() { }), ownAliases);
        } catch (IOException exception) {
            throw new IllegalStateException("Tally's jar is missing " + FILE, exception);
        }
    }

    Map<String, Group> byName() {
        Map<String, Group> groups = new LinkedHashMap<>();
        sections.values().forEach(groups::putAll);
        return groups;
    }
}
