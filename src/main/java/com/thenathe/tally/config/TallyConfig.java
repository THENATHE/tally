package com.thenathe.tally.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.google.gson.reflect.TypeToken;
import com.thenathe.tally.ledger.Ledger;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.TextColor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Settings in {@code config/tally.json}, described in the README. Field names are the file's keys, so they never
 * change between versions; keys missing from an older file are filled in from the defaults.
 */
public final class TallyConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger("tally");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final String FILE_NAME = "tally.json";
    private static final String DEFAULT_ALIASES = "/tally/default-aliases.json";
    /** Volatile since the first to ask can be one of the threads that load data packs. */
    private static volatile TallyConfig current;

    /** Which barrels golems put things into. */
    public enum Barrels {
        /** Only barrels with a rule sign. */
        SIGNED,
        /** Barrels work exactly like chests. */
        ALL,
        NONE
    }

    /** Off: golems behave as in vanilla. */
    public boolean enabled = true;
    public int searchRadius = 32;
    public int verticalSearchRadius = 8;
    /** Items carried at once; 0 means a full stack of the item. */
    public int carryAmount = 0;
    /** How many chests high a golem reaches from the floor it stands on. */
    public int reachHeight = 4;
    /** A source chest is left alone until nothing new has come in for this many ticks, unless a full load is waiting. */
    public int settleTicks = 40;
    /** How long a golem spends at a chest. Sixty is vanilla, and where the animation ends. */
    public int interactionTicks = 20;
    /** How fast golems walk, times vanilla. */
    public double speedMultiplier = 2.0;
    public Barrels barrels = Barrels.SIGNED;

    public boolean signRules = true;
    public boolean signFeedback = true;
    public boolean signColors = true;
    public String workingColor = "#005A10";
    public String notUnderstoodColor = "#9E0000";
    /** The same two on signs of darker wood, where the deep shades can't be read. */
    public String workingColorOnDarkWood = "#5CFF5C";
    public String notUnderstoodColorOnDarkWood = "#FF7A6B";

    /** Whether copper ledgers count, open and can be crafted. */
    public boolean ledgers = true;
    /** The most items one ledger can list. */
    public int ledgerSize = Ledger.MAX_ITEMS;
    /** Whether a ledger on the cursor takes up the items it is clicked on. */
    public boolean ledgerQuickAdd = true;

    /** Words a rule may contain without them meaning anything. */
    public List<String> ignoredWords = new ArrayList<>(List.of("all", "any", "the", "other", "stuff", "things", "misc"));
    /** Extra words and the rules they stand for. */
    public Map<String, List<String>> aliases = defaultAliases();

    public static TallyConfig get() {
        TallyConfig settings = current;
        return settings != null ? settings : loadOnce();
    }

    private static synchronized TallyConfig loadOnce() {
        if (current == null) {
            current = load();
        }
        return current;
    }

    /** Has the file read again for the next world. Its data packs load before its server starts. */
    public static void forget() {
        current = null;
    }

    /** Uses {@code settings} without touching the file, for tests. */
    public static void use(TallyConfig settings) {
        current = settings.validated();
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
    }

    private static TallyConfig load() {
        if (!Files.isRegularFile(file())) {
            TallyConfig defaults = new TallyConfig().validated();
            defaults.save();
            return defaults;
        }
        TallyConfig read = read();
        return read != null ? read : new TallyConfig().validated();
    }

    /** Reads the file again; false, with the old settings kept, if it couldn't be read. */
    public static boolean reload() {
        if (current == null || !Files.isRegularFile(file())) {
            current = load();
            return true;
        }
        TallyConfig read = read();
        if (read == null) {
            return false;
        }
        current = read;
        return true;
    }

    private static TallyConfig read() {
        String kept = "The file is left as it is, and " + (current == null ? "the defaults" : "the settings from before") + " are used until it is corrected.";
        try {
            TallyConfig read = fromJson(Files.readString(file()));
            if (read != null) {
                return read;
            }
            LOGGER.error("{} is empty. {}", file(), kept);
        } catch (IOException | JsonParseException failure) {
            LOGGER.error("{} can't be read: {}. {}", file(), failure.toString(), kept);
        }
        return null;
    }

    /**
     * Reads each setting by itself, so that a slip in one of them doesn't cost the server all the others. What can't
     * be used is named in the log. Null for an empty file.
     */
    public static TallyConfig fromJson(String json) {
        JsonElement file = JsonParser.parseString(json);
        if (file.isJsonNull()) {
            return null;
        }
        if (!file.isJsonObject()) {
            throw new JsonParseException("it has to start with { and end with }");
        }
        JsonObject settings = GSON.toJsonTree(new TallyConfig()).getAsJsonObject();
        for (Map.Entry<String, JsonElement> written : file.getAsJsonObject().entrySet()) {
            String name = written.getKey();
            if (!settings.has(name)) {
                LOGGER.warn("tally.json: there is no setting called \"{}\"", name);
                continue;
            }
            JsonElement value = readable(name, written.getValue());
            if (value != null) {
                settings.add(name, value);
            } else {
                LOGGER.warn("tally.json: {} can't be {}; using {}", name, written.getValue(), settings.get(name));
            }
        }
        return GSON.fromJson(settings, TallyConfig.class).validated();
    }

    /** The value in the form the setting needs, or null if it has none. A null in the file is left to {@link #validated()}. */
    private static JsonElement readable(String name, JsonElement value) {
        JsonElement tidied = switch (name) {
            case "aliases" -> value.isJsonObject() ? tidiedAliases(value.getAsJsonObject()) : value;
            case "barrels" -> value.isJsonPrimitive() ? new JsonPrimitive(value.getAsString().toUpperCase(Locale.ROOT)) : value;
            default -> value;
        };
        JsonObject alone = new JsonObject();
        alone.add(name, tidied);
        try {
            JsonElement read = GSON.toJsonTree(GSON.fromJson(alone, TallyConfig.class)).getAsJsonObject().get(name);
            return tidied.isJsonNull() || read != null && means(tidied, read) ? tidied : null;
        } catch (JsonParseException | IllegalStateException | IllegalArgumentException unusable) {
            return null;
        }
    }

    /** Gson takes any text for false, cuts whole numbers out of others, and drops names an enum doesn't have. */
    private static boolean means(JsonElement written, JsonElement read) {
        if (!(read instanceof JsonPrimitive value)) {
            return true;
        }
        return value.isNumber() ? value.getAsDouble() == written.getAsDouble() : value.getAsString().equalsIgnoreCase(written.getAsString());
    }

    /** One rule may stand without its brackets, and an alias that makes no sense doesn't take the others with it. */
    private static JsonObject tidiedAliases(JsonObject written) {
        JsonObject aliases = new JsonObject();
        written.entrySet().forEach(alias -> {
            JsonElement rules = alias.getValue();
            if (rules.isJsonPrimitive()) {
                JsonArray single = new JsonArray();
                single.add(rules);
                rules = single;
            }
            boolean usable = rules.isJsonNull() || rules.isJsonArray()
                    && rules.getAsJsonArray().asList().stream().allMatch(rule -> rule.isJsonNull() || rule.isJsonPrimitive());
            if (usable) {
                aliases.add(alias.getKey(), rules);
            } else {
                LOGGER.warn("tally.json: the alias \"{}\" needs a list of rules, not {}", alias.getKey(), rules);
            }
        });
        return aliases;
    }

    public String toJson() {
        return GSON.toJson(this);
    }

    private void save() {
        Path file = file();
        try {
            Files.createDirectories(file.getParent());
            Path temporary = file.resolveSibling(FILE_NAME + ".tmp");
            Files.writeString(temporary, toJson() + "\n");
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException failure) {
            LOGGER.warn("Couldn't save {}", file, failure);
        }
    }

    /** Keeps every number in its documented range and fills in what a hand-edited file set to null. */
    private TallyConfig validated() {
        searchRadius = (int) inRange("searchRadius", searchRadius, 1, 64);
        verticalSearchRadius = (int) inRange("verticalSearchRadius", verticalSearchRadius, 1, 32);
        carryAmount = (int) inRange("carryAmount", carryAmount, 0, 99);
        reachHeight = (int) inRange("reachHeight", reachHeight, 1, 8);
        settleTicks = (int) inRange("settleTicks", settleTicks, 0, 1200);
        interactionTicks = (int) inRange("interactionTicks", interactionTicks, 10, 60);
        speedMultiplier = Double.isNaN(speedMultiplier) ? 1.0 : inRange("speedMultiplier", speedMultiplier, 0.5, 4.0);
        ledgerSize = (int) inRange("ledgerSize", ledgerSize, 1, Ledger.MAX_ITEMS);
        barrels = barrels == null ? Barrels.SIGNED : barrels;
        TallyConfig defaults = new TallyConfig();
        workingColor = validColor(workingColor, defaults.workingColor);
        notUnderstoodColor = validColor(notUnderstoodColor, defaults.notUnderstoodColor);
        workingColorOnDarkWood = validColor(workingColorOnDarkWood, defaults.workingColorOnDarkWood);
        notUnderstoodColorOnDarkWood = validColor(notUnderstoodColorOnDarkWood, defaults.notUnderstoodColorOnDarkWood);
        ignoredWords = ignoredWords == null ? new ArrayList<>() : ignoredWords;
        ignoredWords.removeIf(word -> word == null);
        ignoredWords.replaceAll(word -> word.strip().toLowerCase(Locale.ROOT));
        aliases = aliases == null ? new LinkedHashMap<>() : aliases;
        aliases.values().removeIf(rules -> rules == null);
        aliases.values().forEach(rules -> rules.removeIf(rule -> rule == null));
        return this;
    }

    private static double inRange(String name, double value, double lowest, double highest) {
        double usable = Math.clamp(value, lowest, highest);
        if (usable != value) {
            DecimalFormat plain = new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.ROOT));
            LOGGER.warn("tally.json: {} can be {} to {}, not {}; using {}", name, plain.format(lowest), plain.format(highest), plain.format(value), plain.format(usable));
        }
        return usable;
    }

    private static String validColor(String color, String fallback) {
        if (color != null && TextColor.parseColor(color).isSuccess()) {
            return color;
        }
        LOGGER.warn("tally.json: {} is not a colour; using {}", color, fallback);
        return fallback;
    }

    /** The aliases the owner added or changed. The table that came with Tally is in every settings file, so being there says nothing. */
    public Set<String> ownAliases() {
        Map<String, List<String>> shipped = defaultAliases();
        return aliases.keySet().stream().filter(alias -> !aliases.get(alias).equals(shipped.get(alias))).collect(Collectors.toSet());
    }

    public static TextColor color(String color) {
        return TextColor.parseColor(color).getOrThrow();
    }

    private static Map<String, List<String>> defaultAliases() {
        try (Reader reader = new InputStreamReader(TallyConfig.class.getResourceAsStream(DEFAULT_ALIASES), StandardCharsets.UTF_8)) {
            return GSON.fromJson(reader, new TypeToken<LinkedHashMap<String, List<String>>>() { });
        } catch (IOException exception) {
            throw new IllegalStateException("Tally's jar is missing " + DEFAULT_ALIASES, exception);
        }
    }
}
