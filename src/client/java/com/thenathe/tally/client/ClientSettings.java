package com.thenathe.tally.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** This player's own choices, in {@code config/tally-client.json}. */
final class ClientSettings {
    private static final Logger LOGGER = LoggerFactory.getLogger("tally");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static ClientSettings current;

    boolean signHelper = true;

    static ClientSettings get() {
        if (current == null) {
            current = load();
        }
        return current;
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("tally-client.json");
    }

    private static ClientSettings load() {
        if (Files.isRegularFile(file())) {
            try {
                ClientSettings read = GSON.fromJson(Files.readString(file()), ClientSettings.class);
                if (read != null) {
                    return read;
                }
            } catch (IOException | JsonParseException failure) {
                LOGGER.warn("Couldn't read {}; using the defaults", file(), failure);
            }
        }
        return new ClientSettings();
    }

    void save() {
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), GSON.toJson(this) + "\n");
        } catch (IOException failure) {
            LOGGER.warn("Couldn't save {}", file(), failure);
        }
    }
}
