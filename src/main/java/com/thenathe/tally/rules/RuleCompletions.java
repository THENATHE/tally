package com.thenathe.tally.rules;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Suggests how a half-typed sign line could go on. */
public final class RuleCompletions<T> {
    /** What players sort by besides a material or colour, offered after its name: "#iron_tools". Other groups need a letter typed. */
    private static final List<String> KINDS = List.of("tools", "weapons", "armor", "blocks", "ingots", "nuggets", "logs", "planks", "stairs",
            "slabs", "walls", "fences", "fence_gates", "doors", "trapdoors", "buttons", "pressure_plates", "signs", "hanging_signs", "shelves",
            "boats", "bricks", "wool", "carpets", "beds", "banners", "candles", "concrete", "concrete_powders", "terracotta", "glass", "panes",
            "shulker_boxes", "bundles", "dyes", "ores");

    /**
     * @param line    the whole line once the suggestion is taken
     * @param matches how many items the line then matches
     * @param about   what the group holds that was suggested, or empty
     */
    public record Completion(String line, int matches, String about) {
    }

    private final RuleCompiler<T> compiler;
    private final ItemVocabulary<T> vocabulary;

    public RuleCompletions(RuleCompiler<T> compiler) {
        this.compiler = compiler;
        this.vocabulary = compiler.vocabulary();
    }

    /** At most {@code limit} suggestions, the most useful first. An empty line has none. */
    public List<Completion> complete(String line, int limit) {
        int comma = line.lastIndexOf(',') + 1;
        int start = comma;
        while (start < line.length() && (Character.isWhitespace(line.charAt(start)) || "-!".indexOf(line.charAt(start)) >= 0)) {
            start++;
        }
        String before = line.substring(0, start);
        String rule = line.substring(start);
        if (rule.isEmpty() || rule.startsWith("=") || rule.startsWith("\"") || rule.contains("*")) {
            return List.of();
        }

        int termStart = rule.lastIndexOf(' ') + 1;
        String earlierTerms = rule.substring(0, termStart);
        String term = rule.substring(termStart);
        String mark = !term.isEmpty() && "-!".indexOf(term.charAt(0)) >= 0 ? term.substring(0, 1) : "";
        String partial = term.substring(mark.length()).toLowerCase(Locale.ROOT);

        Map<String, Completion> completions = new LinkedHashMap<>();
        Set<String> endings = new LinkedHashSet<>();
        if (partial.startsWith("#") && line.substring(comma).strip().startsWith("#") && "#dump".startsWith(partial)) {
            addCompletion(completions, before, "#Dump", line);
        }
        addGroups(completions, before, rule, limit);
        addPairs(completions, before, earlierTerms + mark, partial, limit);
        if (partial.startsWith("#")) {
            endings.addAll(tagsStartingWith(partial.substring(1)));
            endings.addAll(groupsWithWord(partial.substring(1)));
        } else if (partial.contains("_") || partial.contains(":")) {
            endings.addAll(idsStartingWith(partial));
        } else {
            endings.addAll(wordsStartingWith(partial, earlierTerms));
        }
        if (completions.size() >= limit) {
            return List.copyOf(completions.values());
        }
        for (String ending : endings) {
            addCompletion(completions, before, earlierTerms + mark + ending, line);
            if (completions.size() >= limit) {
                return List.copyOf(completions.values());
            }
        }
        for (String name : namesStartingWith(rule)) {
            addCompletion(completions, before, name, line);
            if (completions.size() >= limit) {
                break;
            }
        }
        return List.copyOf(completions.values());
    }

    private void addCompletion(Map<String, Completion> completions, String before, String rule, String typed) {
        String line = before + rule;
        int matches = compiler.matches(rule).size();
        if (matches > 0 && !line.equalsIgnoreCase(typed)) {
            completions.putIfAbsent(line, new Completion(line, matches, aboutOnly(rule)));
        }
    }

    /** What a rule that is nothing but a group holds. */
    private String aboutOnly(String rule) {
        Groups.Group group = rule.startsWith("#") ? compiler.builtInGroup(rule.substring(1)) : null;
        return group == null ? "" : group.about();
    }

    /**
     * The groups whose name starts like the text after the last #, which may have spaces in it. A name that is already
     * complete stays the first suggestion, so that Tab doesn't turn "#spruce" into some longer tag.
     */
    private void addGroups(Map<String, Completion> completions, String before, String rule, int limit) {
        int hash = rule.lastIndexOf('#');
        if (hash < 0 || hash > 0 && " -!".indexOf(rule.charAt(hash - 1)) < 0) {
            return;
        }
        String typed = rule.substring(hash + 1);
        String partial = typed.toLowerCase(Locale.ROOT).replace('_', ' ');
        for (String name : groupsStartingWith(partial)) {
            String ending = name.equals(partial) ? typed : typed.contains(" ") ? name : name.replace(' ', '_');
            String completed = rule.substring(0, hash + 1) + ending;
            int matches = compiler.matches(completed).size();
            if (matches > 0 && completions.size() < limit) {
                completions.putIfAbsent(before + completed, new Completion(before + completed, matches, aboutOnly("#" + name)));
            }
        }
    }

    /** Names made of two, once the first is written out: the ones players are likely to want, then any group that starts as typed. */
    private void addPairs(Map<String, Completion> completions, String before, String earlier, String partial, int limit) {
        if (!partial.startsWith("#") || partial.contains(":")) {
            return;
        }
        String typed = partial.substring(1);
        int end = typed.endsWith("_") ? typed.length() - 1 : typed.length();
        for (int cut = end; cut > 0 && completions.size() < limit; cut = typed.lastIndexOf('_', cut - 1)) {
            String first = typed.substring(0, cut);
            String second = cut == typed.length() ? "" : typed.substring(cut + 1);
            if (!compiler.isName(first) || first.endsWith("_farm")) {
                continue;
            }
            int whole = compiler.matches("#" + first).size();
            Set<Set<T>> offered = new HashSet<>();
            completions.values().forEach(completion -> offered.add(compiler.matches(completion.line().substring(before.length()))));
            for (String kind : kindsStartingWith(second)) {
                String rule = earlier + "#" + first + "_" + kind;
                Set<T> items = compiler.matches("#" + first + "_" + kind);
                if (!items.isEmpty() && items.size() < whole && offered.add(items) && completions.size() < limit) {
                    completions.putIfAbsent(before + rule, new Completion(before + rule, compiler.matches(rule).size(), ""));
                }
            }
        }
    }

    private List<String> kindsStartingWith(String partial) {
        Set<String> kinds = new LinkedHashSet<>(KINDS);
        if (!partial.isEmpty()) {
            compiler.groupNames().values().forEach(names -> names.forEach(name -> kinds.add(name.replace(' ', '_'))));
        }
        return kinds.stream().filter(kind -> kind.startsWith(partial) && !kind.endsWith("_farm")).toList();
    }

    /** Each group once, by the first of its names that fits; the shortest first. */
    private List<String> groupsStartingWith(String partial) {
        Set<String> names = new LinkedHashSet<>(compiler.ownGroupNames());
        compiler.groupNames().values().forEach(section -> section.forEach(group -> {
            List<String> all = new ArrayList<>(List.of(group));
            all.addAll(compiler.builtInGroup(group).also());
            all.stream().filter(name -> name.startsWith(partial)).findFirst().ifPresent(names::add);
        }));
        return names.stream().filter(name -> name.startsWith(partial))
                .sorted(Comparator.comparingInt(String::length).thenComparing(Comparator.naturalOrder())).toList();
    }

    /** "#farm" finds all farms, "#blocks" the blocks of copper. */
    private List<String> groupsWithWord(String partial) {
        return partial.isEmpty() ? List.of() : compiler.groupNames().values().stream().flatMap(List::stream)
                .filter(name -> name.contains(" " + partial))
                .map(name -> "#" + name.replace(' ', '_'))
                .toList();
    }

    private List<String> tagsStartingWith(String partial) {
        Set<String> tags = new LinkedHashSet<>();
        for (String id : vocabulary.tagIds()) {
            String path = id.substring(id.indexOf(':') + 1);
            if (id.startsWith("tally:")) {
                continue;
            }
            // Without its namespace such a name is the group, which is suggested already.
            if (path.startsWith(partial) && compiler.builtInGroup(path) == null) {
                tags.add("#" + path);
            } else if (partial.contains(":") && id.startsWith(partial)) {
                tags.add("#" + id);
            } else if (id.startsWith("minecraft:") && (RuleCompiler.SHORT_MINECRAFT + path).startsWith(partial) && partial.contains(":")) {
                tags.add("#" + RuleCompiler.SHORT_MINECRAFT + path);
            }
        }
        return tags.stream().sorted(Comparator.comparingInt(String::length).thenComparing(Comparator.naturalOrder())).toList();
    }

    private List<String> idsStartingWith(String partial) {
        List<String> ids = new ArrayList<>();
        for (ItemVocabulary.Entry<T> entry : vocabulary.entries()) {
            if (entry.path().startsWith(partial)) {
                ids.add(entry.path());
            } else if ((entry.namespace() + ":" + entry.path()).startsWith(partial)) {
                ids.add(entry.namespace() + ":" + entry.path());
            } else if (entry.namespace().equals("minecraft") && partial.contains(":") && (RuleCompiler.SHORT_MINECRAFT + entry.path()).startsWith(partial)) {
                ids.add(RuleCompiler.SHORT_MINECRAFT + entry.path());
            }
        }
        ids.sort(Comparator.comparingInt(String::length).thenComparing(Comparator.naturalOrder()));
        return ids;
    }

    /** Aliases, item words and groups, limited to items that fit the terms before; the words that cover the most come first. */
    private List<String> wordsStartingWith(String partial, String earlierTerms) {
        boolean firstWord = earlierTerms.isBlank();
        Set<T> items = firstWord ? vocabulary.all() : compiler.matches(earlierTerms);
        List<String> earlierWords = Words.split(earlierTerms);
        Map<String, Integer> uses = new HashMap<>();
        for (T item : items) {
            for (String word : vocabulary.entry(item).idWords()) {
                if (word.startsWith(partial) && earlierWords.stream().noneMatch(earlier -> Words.same(earlier, word))) {
                    uses.merge(word, 1, Integer::sum);
                }
            }
        }
        List<String> words = new ArrayList<>();
        if (firstWord) {
            compiler.aliasNames().stream().filter(alias -> alias.startsWith(partial)).sorted().forEach(words::add);
        }
        uses.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .forEach(entry -> words.add(entry.getKey()));
        if (firstWord) {
            groupsStartingWith(partial).stream().filter(group -> !compiler.isAlias(group)).forEach(group -> words.add("#" + group.replace(' ', '_')));
        }
        return words;
    }

    private List<String> namesStartingWith(String rule) {
        String typed = String.join(" ", Words.split(rule));
        if (typed.isEmpty()) {
            return List.of();
        }
        List<String> names = new ArrayList<>();
        for (ItemVocabulary.Entry<T> entry : vocabulary.entries()) {
            String name = String.join(" ", entry.idWords());
            if (name.startsWith(typed)) {
                names.add(name);
            }
        }
        names.sort(Comparator.comparingInt(String::length).thenComparing(Comparator.naturalOrder()));
        return names;
    }
}
