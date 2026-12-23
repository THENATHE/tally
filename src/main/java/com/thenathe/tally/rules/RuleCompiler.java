package com.thenathe.tally.rules;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Turns sign text into a {@link ChestRule}. The language is described in the README; in short, a line is one rule
 * (or several, separated by commas) made of terms that must all apply:
 * <pre>
 *   spruce logs     words of the id or name, plurals and case don't matter
 *   #spruce         a group, or an item tag
 *   #iron_tools     what two of them have in common
 *   =stone          only the item called exactly that; "stone" in quotes means the same
 *   minecraft:stone the item with that id; m: is short for minecraft:, also in #m:planks
 *   spruce -leaves  a term left out of this line
 *   -leaves         a line left out of the whole chest
 *   *               everything
 *   #dump           everything, ranked just ahead of *
 * </pre>
 * All lines of a chest are one statement: a new line means the same as a comma, unless the line above ends with an
 * underscore. Then the two are read as one line.
 */
public final class RuleCompiler<T> {
    /** The longest line the game accepts from a player. Commands can write longer ones, which count as not understood. */
    public static final int MAX_LINE_LENGTH = 384;
    private static final String DUMP = "#dump";
    private static final String GROUP_NAMESPACE = "tally:";
    private static final String MINECRAFT = "minecraft:";
    /** What players may write for "minecraft:", since a line of a sign has room for little more than that. */
    static final String SHORT_MINECRAFT = "m:";
    /** The most words the name of a group or tag may have when it is written with spaces. */
    private static final int MAX_NAME_WORDS = 4;
    /** The most words of a name that is looked up in two halves. */
    private static final int MAX_PAIR_WORDS = 6;
    /** A rule can go on in the next line of the same side of a sign, but not from the front to the back. */
    private static final int LINES_PER_SIDE = 4;
    /** "-> Logs" points at the chest. */
    private static final Pattern ARROW = Pattern.compile("-+>|<-+");

    private final ItemVocabulary<T> vocabulary;
    private final Map<String, List<String>> aliases;
    private final Set<String> ignoredWords;
    private final Map<String, String> aliasNamesByForm = new HashMap<>();
    private final Map<String, AliasItems> resolvedAliases = new HashMap<>();
    private final Groups groups;
    private final Map<String, Groups.Group> groupsByName;
    private final Map<String, String> ownAliasesByName = new HashMap<>();
    private final Map<String, String> ownAliasesByForm = new HashMap<>();
    private final Map<String, String> groupNamesByName = new HashMap<>();
    private final Map<String, String> groupNamesByForm = new HashMap<>();
    /** Groups the owner has switched off. Only {@code #tally:name} and other groups still know them. */
    private final Set<String> switchedOff = new HashSet<>();
    private final Map<String, AliasItems> resolvedGroups = new HashMap<>();

    /** The items behind an alias, a group or a tag; {@code everything} when one of its entries is the catch-all. */
    private record AliasItems(BitSet items, boolean everything) {
        static AliasItems ofTag(BitSet items) {
            return items.isEmpty() ? null : new AliasItems(items, false);
        }
    }

    /**
     * Text that is read as one line, although it may be written on several.
     *
     * @param lines where on the sign it stands
     */
    public record Statement(String text, List<Integer> lines) {
    }

    /** What stands behind a {@code #name}, and the last of the terms its name took up. */
    private record HashName(AliasItems named, int lastTerm) {
    }

    /** Items a rule matches, all equally well. */
    private record Matches(BitSet items, Specificity specificity) {
        static Matches of(BitSet items, Specificity.Tier tier) {
            return new Matches(items, new Specificity(tier, items.cardinality()));
        }

        static Matches exactly(int position) {
            BitSet items = new BitSet();
            items.set(position);
            return new Matches(items, Specificity.EXACT);
        }

        /** With fewer items the rule is a more specific one. */
        Matches without(BitSet leftOut) {
            if (!items.intersects(leftOut)) {
                return this;
            }
            BitSet remaining = (BitSet) items.clone();
            remaining.andNot(leftOut);
            return specificity.tier() == Specificity.Tier.EXACT ? new Matches(remaining, specificity) : of(remaining, specificity.tier());
        }
    }

    /** One rule of a line. An item may be in several of its matches, of which the best counts. */
    private record Part(List<Matches> matches, boolean exclusion) {
        boolean understood() {
            return !matches.isEmpty();
        }
    }

    /**
     * @param aliases      extra words, each with the rules it stands for
     * @param ignoredWords words that may be left out of a rule, such as "all" in "all spruce"
     */
    public RuleCompiler(ItemVocabulary<T> vocabulary, Map<String, List<String>> aliases, Set<String> ignoredWords) {
        this(vocabulary, aliases, ignoredWords, Groups.NONE);
    }

    public RuleCompiler(ItemVocabulary<T> vocabulary, Map<String, List<String>> aliases, Set<String> ignoredWords, Groups groups) {
        this.vocabulary = vocabulary;
        this.aliases = aliases;
        this.ignoredWords = ignoredWords;
        this.groups = groups;
        this.groupsByName = groups.byName();
        for (String alias : aliases.keySet()) {
            String name = String.join(" ", Words.split(alias));
            for (String form : Words.forms(name)) {
                aliasNamesByForm.putIfAbsent(form, alias);
            }
        }
        nameGroups();
    }

    private void nameGroups() {
        groupsByName.forEach((name, group) -> {
            groupNamesByName.put(name, name);
            group.also().forEach(other -> groupNamesByName.put(other, name));
        });
        for (String alias : groups.ownAliases()) {
            String name = String.join(" ", Words.split(alias));
            if (aliases.getOrDefault(alias, List.of()).stream().allMatch(String::isBlank)) {
                switchedOff.add(groupNamesByName.get(name));
            } else {
                ownAliasesByName.put(name, alias);
            }
        }
        ownAliasesByName.forEach((name, alias) -> Words.forms(name).forEach(form -> ownAliasesByForm.putIfAbsent(form, alias)));
        groupNamesByName.forEach((name, group) -> Words.forms(name).forEach(form -> groupNamesByForm.putIfAbsent(form, group)));
    }

    public ItemVocabulary<T> vocabulary() {
        return vocabulary;
    }

    public Set<String> aliasNames() {
        return aliases.keySet();
    }

    /** Whether this works as a word of its own, without a #. */
    boolean isAlias(String name) {
        return alias(name) != null;
    }

    /** The entries of the alias table that stand for no item, by alias: misspelt ones, and ones that name another alias. */
    public Map<String, List<String>> aliasRulesNotUnderstood() {
        Map<String, List<String>> unknown = new LinkedHashMap<>();
        aliases.forEach((alias, rules) -> addRulesWithoutItems(unknown, alias, rules, false));
        return unknown;
    }

    /** The same for the built-in groups, whose items may be gone from a tag. */
    public Map<String, List<String>> groupRulesNotUnderstood() {
        Map<String, List<String>> unknown = new LinkedHashMap<>();
        groupsByName.forEach((name, group) -> addRulesWithoutItems(unknown, name, group.items(), true));
        return unknown;
    }

    private void addRulesWithoutItems(Map<String, List<String>> unknown, String name, List<String> rules, boolean builtIn) {
        List<String> withoutItems = rules.stream().filter(rule -> !rule.isBlank() && listItems(rule, builtIn).isEmpty()).toList();
        if (!withoutItems.isEmpty()) {
            unknown.put(name, withoutItems);
        }
    }

    /** The built-in groups in use, by heading, without those that hold nothing or that the owner has replaced. */
    public Map<String, List<String>> groupNames() {
        Map<String, List<String>> names = new LinkedHashMap<>();
        groups.sections().forEach((heading, section) -> {
            List<String> inUse = section.keySet().stream()
                    .filter(name -> !switchedOff.contains(name) && !ownAliasesByName.containsKey(name) && group(name) != null)
                    .toList();
            if (!inUse.isEmpty()) {
                names.put(heading, inUse);
            }
        });
        return names;
    }

    /** The owner's own aliases, which can be written with a # as well. */
    public Set<String> ownGroupNames() {
        return Collections.unmodifiableSet(new TreeSet<>(ownAliasesByName.keySet()));
    }

    /** The built-in group a player means by {@code #name}, or null if there is none or something else goes by that name. */
    public Groups.Group builtInGroup(String name) {
        String plain = String.join(" ", Words.split(name));
        String group = groupNamesByName.get(plain);
        return ownAliasesByName.containsKey(plain) || switchedOff.contains(group) ? null : groupsByName.get(group);
    }

    /** The rule for a chest whose signs together say {@code lines}. */
    public ChestRule<T> compile(List<String> lines) {
        Set<Matches> asked = new LinkedHashSet<>();
        Map<String, Part> partsByText = new HashMap<>();
        BitSet excluded = new BitSet();
        LineStatus[] statuses = new LineStatus[lines.size()];
        boolean onlyExclusions = true;
        boolean isRule = false;
        for (Statement statement : statements(lines)) {
            List<Part> parts = compileLine(statement.text(), partsByText);
            statement.lines().forEach(line -> statuses[line] = status(parts));
            for (Part part : parts) {
                isRule |= part.understood();
                if (part.exclusion()) {
                    part.matches().forEach(matches -> excluded.or(matches.items()));
                } else {
                    onlyExclusions = false;
                    asked.addAll(part.matches());
                }
            }
        }
        // A misspelt line beside exclusions doesn't count as absent, or a typo would open the chest to everything.
        if (onlyExclusions && !excluded.isEmpty()) {
            asked.add(everything());
        }
        return new ChestRule<>(bestMatches(asked, excluded), isRule, lines, List.of(statuses));
    }

    /** The lines of one or more signs, with those put together that a trailing underscore joins. */
    public static List<Statement> statements(List<String> lines) {
        List<Statement> statements = new ArrayList<>();
        for (int first = 0; first < lines.size(); first++) {
            String text = lines.get(first);
            List<Integer> joined = new ArrayList<>(List.of(first));
            int next = first + 1;
            while (endsUnfinished(text)) {
                text = text.stripTrailing();
                if (next == lines.size() || next % LINES_PER_SIDE == 0 || lines.get(next).isBlank()) {
                    text = text.substring(0, text.length() - 1);
                    break;
                }
                String continued = lines.get(next).strip();
                boolean sameWord = Character.isLetterOrDigit(continued.charAt(0));
                text = (sameWord ? text : text.substring(0, text.length() - 1) + " ") + continued;
                joined.add(next++);
            }
            statements.add(new Statement(text, List.copyOf(joined)));
            first = next - 1;
        }
        return statements;
    }

    /** "#light_blue_", but not a frame such as "_Logs_" or an underline. */
    private static boolean endsUnfinished(String line) {
        String text = line.strip();
        return text.length() > 1 && text.endsWith("_") && !text.startsWith("_") && Character.isLetterOrDigit(text.charAt(text.length() - 2));
    }

    /** Each item with the most specific of the matches it is in. */
    private Map<T, Specificity> bestMatches(Set<Matches> asked, BitSet excluded) {
        List<Matches> bestFirst = asked.stream()
                .map(matches -> matches.without(excluded))
                .sorted(Comparator.comparing(Matches::specificity).reversed())
                .toList();
        Map<T, Specificity> accepted = new LinkedHashMap<>();
        BitSet done = new BitSet();
        for (Matches matches : bestFirst) {
            matches.without(done).items().stream().forEach(position -> accepted.put(vocabulary.item(position).item(), matches.specificity()));
            done.or(matches.items());
        }
        return accepted;
    }

    /** What one line asks for on its own or, if there is nothing but exclusions in it, what it leaves out. For previews. */
    public Set<T> matches(String line) {
        BitSet asked = new BitSet();
        BitSet excluded = new BitSet();
        for (Part part : compileLine(line, new HashMap<>())) {
            part.matches().forEach(matches -> (part.exclusion() ? excluded : asked).or(matches.items()));
        }
        if (asked.isEmpty()) {
            return vocabulary.itemsAt(excluded);
        }
        asked.andNot(excluded);
        return vocabulary.itemsAt(asked);
    }

    private static LineStatus status(List<Part> parts) {
        if (parts.isEmpty()) {
            return LineStatus.BLANK;
        }
        return parts.stream().allMatch(Part::understood) ? LineStatus.UNDERSTOOD : LineStatus.NOT_UNDERSTOOD;
    }

    /** @param known parts already compiled for this sign, since nothing keeps a sign from saying the same thing hundreds of times */
    private List<Part> compileLine(String line, Map<String, Part> known) {
        if (line.length() > MAX_LINE_LENGTH) {
            return List.of(new Part(List.of(), false));
        }
        List<Part> parts = new ArrayList<>();
        for (String text : stripBorder(line).split(",")) {
            String part = text.strip();
            if (!part.isEmpty()) {
                parts.add(known.computeIfAbsent(part, this::compilePart));
            }
        }
        return parts;
    }

    private Part compilePart(String text) {
        boolean exclusion = isExclusionMark(text.charAt(0));
        return new Part(exclusion ? compileExclusion(text.substring(1), true) : compileExpression(text, true), exclusion);
    }

    /** Takes away an arrow or a frame such as {@code [Logs]} or {@code - Logs -}, which would read as an exclusion. */
    private static String stripBorder(String line) {
        String text = ARROW.matcher(line).replaceAll(" ").strip();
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

    /** "Not the dump" has no meaning, so it counts as not understood instead of as leaving out everything. */
    private List<Matches> compileExclusion(String expression, boolean aliasesAllowed) {
        List<Matches> matched = compileExpression(expression, aliasesAllowed);
        return matched.stream().anyMatch(matches -> matches.specificity().tier() == Specificity.Tier.DUMP) ? List.of() : matched;
    }

    /** What the terms of one rule match together, or nothing if any of them is unknown. */
    private List<Matches> compileExpression(String expression, boolean aliasesAllowed) {
        String text = expression.strip();
        if (text.startsWith("=")) {
            return exactly(text.substring(1));
        }
        if (text.length() > 2 && text.startsWith("\"") && text.endsWith("\"")) {
            return exactly(text.substring(1, text.length() - 1));
        }

        List<String> words = new ArrayList<>();
        List<BitSet> tagged = new ArrayList<>();
        BitSet leftOut = new BitSet();
        boolean anything = false;
        boolean dump = false;
        boolean nextIsLeftOut = false;
        boolean groupOfEverything = false;
        String[] terms = text.split("\\s+");
        for (int index = 0; index < terms.length; index++) {
            String term = terms[index];
            boolean exclusion = nextIsLeftOut || !term.isEmpty() && isExclusionMark(term.charAt(0));
            String body = !term.isEmpty() && isExclusionMark(term.charAt(0)) ? term.substring(1) : term;
            nextIsLeftOut = exclusion && body.isEmpty();
            if (body.isEmpty()) {
                continue;
            }
            if (body.startsWith("#") && !body.equalsIgnoreCase(DUMP)) {
                HashName name = hashName(terms, index, body.substring(1), exclusion, aliasesAllowed);
                if (name == null) {
                    return List.of();
                }
                index = name.lastTerm();
                if (exclusion) {
                    leftOut.or(name.named().items());
                } else {
                    tagged.add(name.named().items());
                    groupOfEverything |= name.named().everything();
                }
            } else if (exclusion) {
                List<Matches> matched = compileExclusion(body, aliasesAllowed);
                if (matched.isEmpty()) {
                    return List.of();
                }
                matched.forEach(matches -> leftOut.or(matches.items()));
            } else if (body.equals("*")) {
                anything = true;
            } else if (body.equalsIgnoreCase(DUMP)) {
                dump = true;
            } else if (body.contains(":")) {
                return exactMatch(positionById(body));
            } else {
                words.addAll(Words.split(body));
            }
        }

        dropIgnoredWords(words, dump || !tagged.isEmpty());
        List<Matches> matched;
        if (dump) {
            // A whole chest is a dump or it isn't, and a group in the settings can't be one.
            boolean alone = aliasesAllowed && tagged.isEmpty() && words.isEmpty();
            matched = alone ? List.of(Matches.of(vocabulary.allItems(), Specificity.Tier.DUMP)) : List.of();
        } else if (groupOfEverything && tagged.size() == 1 && words.isEmpty()) {
            matched = List.of(Matches.of(tagged.getFirst(), Specificity.Tier.ANYTHING));
        } else if (!tagged.isEmpty()) {
            matched = matchTags(tagged, words, aliasesAllowed);
        } else if (!words.isEmpty()) {
            matched = matchWords(words, aliasesAllowed);
        } else {
            matched = anything ? List.of(everything()) : List.of();
        }
        return matched.stream().map(matches -> matches.without(leftOut)).filter(matches -> !matches.items().isEmpty()).toList();
    }

    /** Unless they belong to the name of an item, such as "Heart of the Sea", or are all there is. */
    private void dropIgnoredWords(List<String> words, boolean otherTerms) {
        List<String> meaningful = new ArrayList<>(words);
        meaningful.removeIf(ignoredWords::contains);
        boolean dropping = meaningful.size() < words.size() && (!meaningful.isEmpty() || otherTerms);
        if (dropping && itemNamed(words, withWords(words, false)) < 0) {
            words.retainAll(meaningful);
        }
    }

    private Matches everything() {
        return Matches.of(vocabulary.allItems(), Specificity.Tier.ANYTHING);
    }

    private static List<Matches> exactMatch(int position) {
        return position < 0 ? List.of() : List.of(Matches.exactly(position));
    }

    private List<Matches> exactly(String name) {
        int byId = positionById(name.strip());
        if (byId >= 0) {
            return exactMatch(byId);
        }
        List<String> words = Words.split(name);
        return words.isEmpty() ? List.of() : exactMatch(itemNamed(words, withWords(words, false)));
    }

    /** Of a mod that is really called "m", its own items come first. */
    private int positionById(String written) {
        String id = written.toLowerCase(Locale.ROOT);
        int position = vocabulary.byId(id);
        return position < 0 && id.startsWith(SHORT_MINECRAFT) ? vocabulary.byId(withLongNamespace(id)) : position;
    }

    private static String withLongNamespace(String id) {
        return MINECRAFT + id.substring(SHORT_MINECRAFT.length());
    }

    /** The name of a tag with {@code m:} written out, unless a mod that is really called "m" has a tag of that name. */
    public String fullTagName(String written) {
        String id = written.toLowerCase(Locale.ROOT);
        return id.startsWith(SHORT_MINECRAFT) && tagOrPlural(id).isEmpty() ? withLongNamespace(id) : id;
    }

    /**
     * The group or tag whose name starts at a term. Names of several words may be written with spaces, so the longest
     * name comes first: "#dark oak stairs" is the group "dark oak" and the word "stairs". When no such words exist among
     * its items, as in "#iron weapons", they may be the name of another group; not after a minus within a rule, where
     * words belong to the rule. Null if there is no such name.
     */
    private HashName hashName(String[] terms, int first, String firstWord, boolean exclusion, boolean onSign) {
        List<String> names = new ArrayList<>(List.of(firstWord.toLowerCase(Locale.ROOT)));
        for (int next = first + 1; next < terms.length && names.size() < MAX_NAME_WORDS && isPlainWord(terms[next]); next++) {
            names.add(names.getLast() + "_" + terms[next].toLowerCase(Locale.ROOT));
        }
        for (int words = names.size(); words > 0; words--) {
            AliasItems named = named(names.get(words - 1), onSign);
            if (named != null) {
                HashName withNext = exclusion ? null : withNextName(named, names, words, first, onSign);
                return withNext != null ? withNext : new HashName(named, first + words - 1);
            }
        }
        for (int words = names.size(); words > 0; words--) {
            BitSet common = pair(names.get(words - 1), onSign);
            if (common != null) {
                return new HashName(new AliasItems(common, false), first + words - 1);
            }
        }
        return null;
    }

    /** "#iron weapons": no item of iron has that word, but it is a group. Null if words are all that is meant. */
    private HashName withNextName(AliasItems named, List<String> names, int used, int first, boolean onSign) {
        String usedName = names.get(used - 1);
        if (named.items().intersects(withWords(Words.split(names.getLast().substring(usedName.length())), onSign))) {
            return null;
        }
        for (int words = names.size(); words > used; words--) {
            BitSet common = common(named.items(), half(Words.split(names.get(words - 1).substring(usedName.length())), onSign));
            if (common != null) {
                return new HashName(new AliasItems(common, false), first + words - 1);
            }
        }
        return null;
    }

    /**
     * What a name such as "iron_tools" means that is no group or tag itself: the items the two halves of it share. Of the
     * places to cut, the one furthest to the right that leaves any items counts, so "dark_oak_stairs" is cut before
     * "stairs". A name with a namespace is that of a tag and never cut. The first of these that finds something:
     * <ol>
     *   <li>both halves are groups or tags;</li>
     *   <li>the whole is the name of an item, as "oak_leaves" is, which aren't in the group of oak;</li>
     *   <li>one half is a group or tag and the other is words of the items, as in "wooden_tools".</li>
     * </ol>
     */
    private BitSet pair(String name, boolean onSign) {
        List<String> words = Words.split(name);
        if (name.contains(":") || words.size() < 2 || words.size() > MAX_PAIR_WORDS) {
            return null;
        }
        List<BitSet> starts = new ArrayList<>();
        List<BitSet> ends = new ArrayList<>();
        for (int cut = 1; cut < words.size(); cut++) {
            starts.add(half(words.subList(0, cut), onSign));
            ends.add(half(words.subList(cut, words.size()), onSign));
        }
        for (int cut = starts.size(); cut > 0; cut--) {
            BitSet common = common(starts.get(cut - 1), ends.get(cut - 1));
            if (common != null) {
                return common;
            }
        }
        int item = itemNamed(words, withWords(words, false));
        if (item >= 0) {
            return Matches.exactly(item).items();
        }
        for (int cut = starts.size(); cut > 0; cut--) {
            BitSet common = common(starts.get(cut - 1), withWords(words.subList(cut, words.size()), false));
            common = common != null ? common : common(withWords(words.subList(0, cut), false), ends.get(cut - 1));
            if (common != null) {
                return common;
            }
        }
        return null;
    }

    private BitSet half(List<String> words, boolean onSign) {
        AliasItems named = named(String.join("_", words), onSign);
        return named == null || named.everything() ? null : named.items();
    }

    private static BitSet common(BitSet first, BitSet second) {
        if (first == null || second == null || !first.intersects(second)) {
            return null;
        }
        BitSet common = (BitSet) first.clone();
        common.and(second);
        return common;
    }

    /** Whether {@code #name} is a group or tag by itself, not made of two. */
    boolean isName(String name) {
        return half(Words.split(name), true) != null;
    }

    private static boolean isPlainWord(String term) {
        return !term.isEmpty() && Character.isLetterOrDigit(term.charAt(0)) && !term.contains(":") && !term.contains("*");
    }

    /**
     * What {@code #id} stands for. On a sign the owner's own aliases come first, then the built-in groups, then item tags,
     * then the aliases that came with Tally; a name written exactly goes before one that only fits as a plural. Inside an
     * alias an item tag comes first, so that rules from before there were groups keep their meaning.
     */
    private AliasItems named(String id, boolean onSign) {
        if (id.startsWith(GROUP_NAMESPACE)) {
            AliasItems group = groupOrPlural(id.substring(GROUP_NAMESPACE.length()));
            return group != null ? group : AliasItems.ofTag(vocabulary.tagged(id));
        }
        if (groups == Groups.NONE || id.contains(":")) {
            return AliasItems.ofTag(tagItems(id));
        }
        if (!onSign) {
            AliasItems tag = AliasItems.ofTag(tagItems(id));
            return tag != null ? tag : groupOrPlural(id);
        }

        String name = String.join(" ", Words.split(id));
        List<Supplier<AliasItems>> meanings = List.of(
                () -> aliasItems(ownAliasesByName.get(name)),
                () -> groupInUse(groupNamesByName.get(name)),
                () -> AliasItems.ofTag(vocabulary.tagged(id)),
                () -> aliasItems(byForm(ownAliasesByForm, name)),
                () -> groupInUse(byForm(groupNamesByForm, name)),
                () -> AliasItems.ofTag(tagItems(id)),
                () -> alias(name));
        return meanings.stream().map(Supplier::get).filter(Objects::nonNull).findFirst().orElse(null);
    }

    private AliasItems groupOrPlural(String written) {
        String name = String.join(" ", Words.split(written));
        AliasItems group = group(groupNamesByName.get(name));
        return group != null ? group : group(byForm(groupNamesByForm, name));
    }

    private AliasItems groupInUse(String name) {
        return switchedOff.contains(name) ? null : group(name);
    }

    private static String byForm(Map<String, String> namesByForm, String name) {
        return Words.forms(name).stream().map(namesByForm::get).filter(Objects::nonNull).findFirst().orElse(null);
    }

    /** The items of the built-in group with this name, or null if there is none or nothing in it. */
    private AliasItems group(String name) {
        if (name == null) {
            return null;
        }
        if (!resolvedGroups.containsKey(name)) {
            // Seen as empty meanwhile, so groups that name each other can't loop.
            resolvedGroups.put(name, null);
            resolvedGroups.put(name, resolve(groupsByName.get(name).items(), true));
        }
        return resolvedGroups.get(name);
    }

    private BitSet tagItems(String id) {
        return tagOrPlural(fullTagName(id));
    }

    private BitSet tagOrPlural(String id) {
        BitSet items = vocabulary.tagged(id);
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

    private List<Matches> matchTags(List<BitSet> tagged, List<String> words, boolean aliasesAllowed) {
        BitSet common = withWords(words, aliasesAllowed);
        tagged.forEach(common::and);
        return List.of(Matches.of(common, Specificity.Tier.MATCHING));
    }

    private List<Matches> matchWords(List<String> words, boolean aliasesAllowed) {
        AliasItems wholeAlias = aliasesAllowed ? alias(String.join(" ", words)) : null;
        BitSet common = withWords(words, aliasesAllowed && words.size() > 1);
        List<Matches> matched = new ArrayList<>(exactMatch(itemNamed(words, common)));
        if (wholeAlias != null && wholeAlias.everything()) {
            matched.add(Matches.of(wholeAlias.items(), Specificity.Tier.ANYTHING));
        } else if (wholeAlias != null) {
            common.or(wholeAlias.items());
        }
        matched.add(Matches.of(common, Specificity.Tier.MATCHING));
        return matched;
    }

    /** The items all these words fit; a set of its own that may be changed. */
    private BitSet withWords(List<String> words, boolean aliasesAllowed) {
        BitSet common = (BitSet) vocabulary.allItems().clone();
        for (String word : words) {
            BitSet items = vocabulary.withWord(word);
            AliasItems alias = aliasesAllowed ? alias(word) : null;
            if (alias != null) {
                items = (BitSet) items.clone();
                items.or(alias.items());
            }
            common.and(items);
        }
        return common;
    }

    /**
     * The position of the one item these words name, or -1. The id as written comes first, so "bricks" is the block
     * and "brick" the item; then the id with plurals ignored; then the English name, if only one item has it.
     */
    private int itemNamed(List<String> words, BitSet candidates) {
        int byId = -1;
        int byName = -1;
        int sameName = 0;
        for (int position = candidates.nextSetBit(0); position >= 0; position = candidates.nextSetBit(position + 1)) {
            ItemVocabulary.Entry<T> entry = vocabulary.item(position);
            if (entry.idWords().equals(words)) {
                return position;
            }
            if (byId < 0 && Words.samePhrase(entry.idWords(), words)) {
                byId = position;
            }
            if (Words.samePhrase(entry.nameWords(), words)) {
                byName = position;
                sameName++;
            }
        }
        if (byId >= 0) {
            return byId;
        }
        return sameName == 1 ? byName : -1;
    }

    private AliasItems alias(String name) {
        return aliasItems(byForm(aliasNamesByForm, name));
    }

    /** The items of the alias with this key in the table. Its own rules cannot use aliases, so the table can never loop. */
    private AliasItems aliasItems(String alias) {
        return alias == null ? null : resolvedAliases.computeIfAbsent(alias, key -> resolve(aliases.get(key), false));
    }

    private AliasItems resolve(List<String> rules, boolean builtIn) {
        BitSet items = new BitSet();
        BitSet excluded = new BitSet();
        boolean everything = false;
        for (String rule : rules) {
            String text = rule.strip();
            if (text.isEmpty()) {
                continue;
            }
            everything |= text.equals("*");
            boolean exclusion = isExclusionMark(text.charAt(0));
            BitSet target = exclusion ? excluded : items;
            target.or(listItems(text, builtIn));
        }
        items.andNot(excluded);
        return items.isEmpty() ? null : new AliasItems(items, everything);
    }

    /** What one entry of an alias or a built-in group matches, whether it adds those items or leaves them out. */
    private BitSet listItems(String rule, boolean builtIn) {
        String text = rule.strip();
        text = isExclusionMark(text.charAt(0)) ? text.substring(1) : text;
        if (builtIn && text.length() > 1 && text.contains("*")) {
            return vocabulary.withPath(Pattern.compile(text.replace("*", ".*")));
        }
        BitSet items = new BitSet();
        compileExpression(text, false).forEach(matches -> items.or(matches.items()));
        return items;
    }
}
