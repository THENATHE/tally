package com.thenathe.tally.rules;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Turns sign text into a {@link ChestRule}. The language is described in the README; in short, a line is one rule
 * (or several, separated by commas) made of terms that must all apply:
 * <pre>
 *   spruce logs     words of the id or name, plurals and case don't matter
 *   #logs           an item tag
 *   =stone          only the item called exactly that; "stone" in quotes means the same
 *   spruce -leaves  a term left out of this line
 *   -leaves         a line left out of the whole chest
 *   *               everything
 * </pre>
 */
public final class RuleCompiler<T> {
    /** Tags with at most this many items count as narrow, which takes in the sixteen-colour families. */
    static final int NARROW_TAG_LIMIT = 16;

    private final ItemVocabulary<T> vocabulary;
    private final Map<String, List<String>> aliases;
    private final Set<String> ignoredWords;
    private final Map<String, String> aliasNamesByForm = new HashMap<>();
    private final Map<String, AliasItems<T>> resolvedAliases = new HashMap<>();

    /** The items behind an alias; {@code everything} when one of its entries is the catch-all. */
    private record AliasItems<T>(Set<T> items, boolean everything) {
    }

    private record Part<T>(Map<T, Specificity> items, boolean exclusion) {
        boolean understood() {
            return !items.isEmpty();
        }
    }

    /**
     * @param aliases      extra words, each with the rules it stands for
     * @param ignoredWords words that may be left out of a rule, such as "all" in "all spruce"
     */
    public RuleCompiler(ItemVocabulary<T> vocabulary, Map<String, List<String>> aliases, Set<String> ignoredWords) {
        this.vocabulary = vocabulary;
        this.aliases = aliases;
        this.ignoredWords = ignoredWords;
        for (String alias : aliases.keySet()) {
            String name = String.join(" ", Words.split(alias));
            for (String form : Words.forms(name)) {
                aliasNamesByForm.putIfAbsent(form, alias);
            }
        }
    }

    public ItemVocabulary<T> vocabulary() {
        return vocabulary;
    }

    public Set<String> aliasNames() {
        return aliases.keySet();
    }

    /** The rule for a chest whose signs together say {@code lines}. */
    public ChestRule<T> compile(List<String> lines) {
        Map<T, Specificity> accepted = new LinkedHashMap<>();
        Set<T> excluded = new LinkedHashSet<>();
        List<LineStatus> statuses = new ArrayList<>();
        boolean onlyExclusions = true;
        for (String line : lines) {
            List<Part<T>> parts = compileLine(line);
            statuses.add(status(parts));
            for (Part<T> part : parts) {
                if (part.exclusion()) {
                    excluded.addAll(part.items().keySet());
                } else {
                    onlyExclusions = false;
                    part.items().forEach((item, specificity) -> accepted.merge(item, specificity, Specificity::better));
                }
            }
        }
        // A misspelt line beside exclusions doesn't count as absent, or a typo would open the chest to everything.
        if (onlyExclusions && !excluded.isEmpty()) {
            accepted.putAll(everything());
        }
        accepted.keySet().removeAll(excluded);
        return new ChestRule<>(accepted, lines, statuses);
    }

    /** What one line matches on its own, before any other line's exclusions. For previews. */
    public Set<T> matches(String line) {
        Set<T> items = new LinkedHashSet<>();
        compileLine(line).forEach(part -> items.addAll(part.items().keySet()));
        return items;
    }

    private static <T> LineStatus status(List<Part<T>> parts) {
        if (parts.isEmpty()) {
            return LineStatus.BLANK;
        }
        return parts.stream().allMatch(Part::understood) ? LineStatus.UNDERSTOOD : LineStatus.NOT_UNDERSTOOD;
    }

    private List<Part<T>> compileLine(String line) {
        List<Part<T>> parts = new ArrayList<>();
        for (String text : stripBorder(line).split(",")) {
            String part = text.strip();
            if (part.isEmpty()) {
                continue;
            }
            boolean exclusion = isExclusionMark(part.charAt(0));
            parts.add(new Part<>(compileExpression(exclusion ? part.substring(1) : part, true), exclusion));
        }
        return parts;
    }

    /** Takes away a decorative frame such as {@code [Logs]} or {@code - Logs -}, which would read as an exclusion. */
    private static String stripBorder(String line) {
        String text = line.strip();
        while (text.length() > 2) {
            char first = text.charAt(0);
            char last = text.charAt(text.length() - 1);
            boolean brackets = first == '[' && last == ']' || first == '(' && last == ')' || first == '<' && last == '>';
            boolean sameMark = first == last && "-=~_|!".indexOf(first) >= 0;
            if (!brackets && !sameMark) {
                break;
            }
            text = text.substring(1, text.length() - 1).strip();
        }
        return text;
    }

    private static boolean isExclusionMark(char character) {
        return character == '-' || character == '!';
    }

    /** What the terms of one rule match together, or nothing if any of them is unknown. */
    private Map<T, Specificity> compileExpression(String expression, boolean aliasesAllowed) {
        String text = expression.strip();
        if (text.startsWith("=")) {
            return exactly(text.substring(1));
        }
        if (text.length() > 2 && text.startsWith("\"") && text.endsWith("\"")) {
            return exactly(text.substring(1, text.length() - 1));
        }

        List<String> words = new ArrayList<>();
        List<Set<T>> tagged = new ArrayList<>();
        Set<T> leftOut = new LinkedHashSet<>();
        boolean anything = false;
        boolean nextIsLeftOut = false;
        for (String term : text.split("\\s+")) {
            boolean exclusion = nextIsLeftOut || !term.isEmpty() && isExclusionMark(term.charAt(0));
            String body = !term.isEmpty() && isExclusionMark(term.charAt(0)) ? term.substring(1) : term;
            nextIsLeftOut = exclusion && body.isEmpty();
            if (body.isEmpty()) {
                continue;
            }
            if (exclusion) {
                Map<T, Specificity> items = compileExpression(body, aliasesAllowed);
                if (items.isEmpty()) {
                    return Map.of();
                }
                leftOut.addAll(items.keySet());
            } else if (body.equals("*")) {
                anything = true;
            } else if (body.startsWith("#")) {
                Set<T> items = tagItems(body.substring(1));
                if (items.isEmpty()) {
                    return Map.of();
                }
                tagged.add(items);
            } else if (body.contains(":")) {
                ItemVocabulary.Entry<T> entry = entryById(body);
                return entry == null ? Map.of() : Map.of(entry.item(), Specificity.EXACT);
            } else {
                words.addAll(Words.split(body));
            }
        }

        dropIgnoredWords(words, !tagged.isEmpty());
        Map<T, Specificity> matched;
        if (!tagged.isEmpty()) {
            matched = matchTags(tagged, words, aliasesAllowed);
        } else if (!words.isEmpty()) {
            matched = matchWords(words, aliasesAllowed);
        } else {
            matched = anything ? everything() : Map.of();
        }
        if (leftOut.isEmpty()) {
            return matched;
        }
        Map<T, Specificity> remaining = new LinkedHashMap<>(matched);
        remaining.keySet().removeAll(leftOut);
        remaining.replaceAll((item, specificity) -> specificity.tier() == Specificity.Tier.EXACT
                ? specificity : new Specificity(specificity.tier(), remaining.size()));
        return remaining;
    }

    private void dropIgnoredWords(List<String> words, boolean otherTerms) {
        List<String> meaningful = new ArrayList<>(words);
        meaningful.removeIf(word -> ignoredWords.contains(word) && vocabulary.withWord(word).isEmpty());
        if (!meaningful.isEmpty() || otherTerms) {
            words.retainAll(meaningful);
        }
    }

    private Map<T, Specificity> everything() {
        return ranked(vocabulary.all(), Specificity.Tier.ANYTHING);
    }

    private Map<T, Specificity> exactly(String name) {
        ItemVocabulary.Entry<T> byId = entryById(name.strip());
        if (byId != null) {
            return Map.of(byId.item(), Specificity.EXACT);
        }
        List<String> words = Words.split(name);
        T item = words.isEmpty() ? null : itemNamed(words, vocabulary.all());
        return item == null ? Map.of() : Map.of(item, Specificity.EXACT);
    }

    private ItemVocabulary.Entry<T> entryById(String id) {
        int colon = id.indexOf(':');
        return colon < 0 ? null : vocabulary.byId(id.substring(0, colon).toLowerCase(Locale.ROOT), id.substring(colon + 1).toLowerCase(Locale.ROOT));
    }

    private Set<T> tagItems(String tag) {
        String id = tag.toLowerCase(Locale.ROOT);
        Set<T> items = vocabulary.tagged(id);
        if (items.isEmpty()) {
            items = vocabulary.tagged(id + "s");
        }
        for (String singular : Words.forms(id)) {
            if (items.isEmpty()) {
                items = vocabulary.tagged(singular);
            }
        }
        return items;
    }

    private Map<T, Specificity> matchTags(List<Set<T>> tagged, List<String> words, boolean aliasesAllowed) {
        Set<T> common = new LinkedHashSet<>(tagged.getFirst());
        tagged.forEach(common::retainAll);
        for (String word : words) {
            common.retainAll(itemsForWord(word, aliasesAllowed));
        }
        boolean narrow = tagged.size() + words.size() > 1 || common.size() <= NARROW_TAG_LIMIT;
        return ranked(common, narrow ? Specificity.Tier.NARROW : Specificity.Tier.BROAD);
    }

    private Map<T, Specificity> matchWords(List<String> words, boolean aliasesAllowed) {
        AliasItems<T> wholeAlias = aliasesAllowed ? alias(String.join(" ", words)) : null;
        Set<T> common = null;
        for (String word : words) {
            Set<T> items = words.size() == 1 ? vocabulary.withWord(word) : itemsForWord(word, aliasesAllowed);
            if (common == null) {
                common = new LinkedHashSet<>(items);
            } else {
                common.retainAll(items);
            }
        }

        Map<T, Specificity> matched = new LinkedHashMap<>();
        if (wholeAlias != null) {
            matched.putAll(ranked(wholeAlias.items(), wholeAlias.everything() ? Specificity.Tier.ANYTHING : Specificity.Tier.ALIAS));
        }
        Specificity.Tier tier = words.size() > 1 ? Specificity.Tier.NARROW : Specificity.Tier.BROAD;
        ranked(common, tier).forEach((item, specificity) -> matched.merge(item, specificity, Specificity::better));
        T named = itemNamed(words, common);
        if (named != null) {
            matched.put(named, Specificity.EXACT);
        }
        return matched;
    }

    private Set<T> itemsForWord(String word, boolean aliasesAllowed) {
        Set<T> items = vocabulary.withWord(word);
        AliasItems<T> alias = aliasesAllowed ? alias(word) : null;
        if (alias != null) {
            items.addAll(alias.items());
        }
        return items;
    }

    /**
     * The one item these words name. The id as written comes first, so "bricks" is the block and "brick" the item;
     * then the id with plurals ignored; then the English name, if only one item has it.
     */
    private T itemNamed(List<String> words, Set<T> candidates) {
        T byId = null;
        T byName = null;
        int sameName = 0;
        for (T item : candidates) {
            ItemVocabulary.Entry<T> entry = vocabulary.entry(item);
            if (entry.idWords().equals(words)) {
                return item;
            }
            if (byId == null && Words.samePhrase(entry.idWords(), words)) {
                byId = item;
            }
            if (Words.samePhrase(entry.nameWords(), words)) {
                byName = item;
                sameName++;
            }
        }
        if (byId != null) {
            return byId;
        }
        return sameName == 1 ? byName : null;
    }

    private AliasItems<T> alias(String name) {
        for (String form : Words.forms(name)) {
            String alias = aliasNamesByForm.get(form);
            if (alias != null) {
                return resolvedAliases.computeIfAbsent(alias, this::resolveAlias);
            }
        }
        return null;
    }

    /** An alias's own rules cannot use aliases, so the table can never loop. */
    private AliasItems<T> resolveAlias(String alias) {
        Set<T> items = new LinkedHashSet<>();
        Set<T> excluded = new LinkedHashSet<>();
        boolean everything = false;
        for (String rule : aliases.get(alias)) {
            String text = rule.strip();
            if (text.isEmpty()) {
                continue;
            }
            everything |= text.equals("*");
            boolean exclusion = isExclusionMark(text.charAt(0));
            Set<T> matched = compileExpression(exclusion ? text.substring(1) : text, false).keySet();
            (exclusion ? excluded : items).addAll(matched);
        }
        items.removeAll(excluded);
        return items.isEmpty() ? null : new AliasItems<>(items, everything);
    }

    private static <T> Map<T, Specificity> ranked(Set<T> items, Specificity.Tier tier) {
        Specificity specificity = new Specificity(tier, items.size());
        Map<T, Specificity> ranked = new LinkedHashMap<>();
        items.forEach(item -> ranked.put(item, specificity));
        return ranked;
    }
}
