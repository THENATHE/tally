package com.thenathe.tally.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
    private static TallyConfig current;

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

    /** Words a rule may contain without them meaning anything. */
    public List<String> ignoredWords = new ArrayList<>(List.of("all", "any", "the", "other", "stuff", "things", "misc"));
    /** Extra words and the rules they stand for. */
    public Map<String, List<String>> aliases = defaultAliases();

    public static TallyConfig get() {
        if (current == null) {
            current = load();
        }
        return current;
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
        if (!Files.isRegularFile(file())) {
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
        try {
            TallyConfig read = fromJson(Files.readString(file()));
            if (read != null) {
                return read;
            }
            LOGGER.warn("{} is empty; leaving it untouched", file());
        } catch (IOException | JsonParseException failure) {
            LOGGER.warn("Couldn't read {}; leaving it untouched", file(), failure);
        }
        return null;
    }

    /** Null for an empty file. */
    public static TallyConfig fromJson(String json) {
        TallyConfig read = GSON.fromJson(json, TallyConfig.class);
        return read == null ? null : read.validated();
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
        searchRadius = Math.clamp(searchRadius, 1, 64);
        verticalSearchRadius = Math.clamp(verticalSearchRadius, 1, 32);
        carryAmount = Math.clamp(carryAmount, 0, 99);
        reachHeight = Math.clamp(reachHeight, 1, 8);
        settleTicks = Math.clamp(settleTicks, 0, 1200);
        interactionTicks = Math.clamp(interactionTicks, 10, 60);
        speedMultiplier = Double.isNaN(speedMultiplier) ? 1.0 : Math.clamp(speedMultiplier, 0.5, 4.0);
        barrels = barrels == null ? Barrels.SIGNED : barrels;
        TallyConfig defaults = new TallyConfig();
        workingColor = validColor(workingColor, defaults.workingColor);
        notUnderstoodColor = validColor(notUnderstoodColor, defaults.notUnderstoodColor);
        workingColorOnDarkWood = validColor(workingColorOnDarkWood, defaults.workingColorOnDarkWood);
        notUnderstoodColorOnDarkWood = validColor(notUnderstoodColorOnDarkWood, defaults.notUnderstoodColorOnDarkWood);
        ignoredWords = ignoredWords == null ? new ArrayList<>() : ignoredWords;
        ignoredWords.removeIf(word -> word == null);
        aliases = aliases == null ? new LinkedHashMap<>() : aliases;
        aliases.values().removeIf(rules -> rules == null);
        aliases.values().forEach(rules -> rules.removeIf(rule -> rule == null));
        return this;
    }

    private static String validColor(String color, String fallback) {
        if (color != null && TextColor.parseColor(color).isSuccess()) {
            return color;
        }
        LOGGER.warn("{} is not a colour; using {}", color, fallback);
        return fallback;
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
