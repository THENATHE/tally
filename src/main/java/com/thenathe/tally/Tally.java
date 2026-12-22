package com.thenathe.tally;

import com.thenathe.tally.command.TallyCommand;
import com.thenathe.tally.config.TallyConfig;
import com.thenathe.tally.golem.GolemSpeed;
import com.thenathe.tally.network.HelperNetworking;
import com.thenathe.tally.rules.RuleBook;
import com.thenathe.tally.storage.StorageIndex;
import java.util.IdentityHashMap;
import java.util.Map;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Copper golems that know what is in every chest around them. The server half, which is the whole mod for golems. */
public final class Tally implements ModInitializer {
    public static final String ID = "tally";
    private static final Logger LOGGER = LoggerFactory.getLogger(ID);
    /** One index per loaded level. Only touched on the server thread. */
    private static final Map<ServerLevel, StorageIndex> INDEXES = new IdentityHashMap<>();
    private static RuleBook rules;

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(ID, path);
    }

    /** The rule language as the running server understands it. */
    public static RuleBook rules() {
        if (rules == null) {
            rules = new RuleBook(TallyConfig.get().aliases, TallyConfig.get().ignoredWords);
        }
        return rules;
    }

    public static StorageIndex index(ServerLevel level) {
        return INDEXES.computeIfAbsent(level, StorageIndex::new);
    }

    @Override
    public void onInitialize() {
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            TallyConfig.reload();
            rules = null;
        });
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> {
            if (success) {
                reload(server);
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            INDEXES.clear();
            rules = null;
        });

        ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> index(level).chunkLoaded(chunk));
        ServerChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> index(level).chunkUnloaded(chunk.getPos()));
        ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((blockEntity, level) -> index(level).added(blockEntity));
        ServerBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((blockEntity, level) -> index(level).removed(blockEntity));
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> GolemSpeed.apply(entity));
        ServerLevelEvents.UNLOAD.register((server, level) -> INDEXES.remove(level));
        ServerTickEvents.END_LEVEL_TICK.register(level -> index(level).tick());

        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> TallyCommand.register(dispatcher));
        HelperNetworking.register();
        LOGGER.info("Tally is ready.");
    }

    /** Reads the settings again and works out every rule afresh; false if the settings file couldn't be read. */
    public static boolean reload(MinecraftServer server) {
        boolean read = TallyConfig.reload();
        rulesChanged(server);
        return read;
    }

    /** Settings, aliases or item tags are different now. */
    public static void rulesChanged(MinecraftServer server) {
        rules = null;
        INDEXES.values().forEach(StorageIndex::rulesChanged);
        GolemSpeed.applyToAll(server);
        HelperNetworking.sendSettingsToAll(server);
    }
}
