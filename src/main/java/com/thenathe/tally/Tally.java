package com.thenathe.tally;

import com.thenathe.tally.command.TallyCommand;
import com.thenathe.tally.config.TallyConfig;
import com.thenathe.tally.golem.GolemSpeed;
import com.thenathe.tally.golem.SortingBehavior;
import com.thenathe.tally.ledger.LedgerClicks;
import com.thenathe.tally.ledger.LedgersCondition;
import com.thenathe.tally.network.HelperNetworking;
import com.thenathe.tally.rules.Groups;
import com.thenathe.tally.rules.RuleBook;
import com.thenathe.tally.storage.StorageIndex;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Consumer;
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
import net.minecraft.world.entity.animal.golem.CopperGolem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Copper golems that know what is in every chest around them. The server half, which is the whole mod for golems. */
public final class Tally implements ModInitializer {
    public static final String ID = "tally";
    private static final Logger LOGGER = LoggerFactory.getLogger(ID);
    /** One index per loaded level. Only touched on the server thread. */
    private static final Map<ServerLevel, StorageIndex> INDEXES = new IdentityHashMap<>();
    private static RuleBook rules;
    private static boolean toldAboutOtherBehavior;
    private static boolean toldAboutShortNamespace;

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(ID, path);
    }

    /** The rule language as the running server understands it. */
    public static RuleBook rules() {
        if (rules == null) {
            TallyConfig config = TallyConfig.get();
            rules = new RuleBook(config.aliases, config.ignoredWords, Groups.builtIn(config.ownAliases()));
            rules.compiler().aliasRulesNotUnderstood().forEach((alias, unknown) ->
                    LOGGER.warn("tally.json: the alias \"{}\" has rules that match no item: {}", alias, unknown));
            rules.compiler().groupRulesNotUnderstood().forEach((group, unknown) ->
                    LOGGER.warn("The built-in group #{} has rules that match no item: {}", group, unknown));
            if (!toldAboutShortNamespace && rules.compiler().vocabulary().hasNamespace("m")) {
                LOGGER.info("A mod or data pack uses the namespace \"m\". On signs, m: means its items and tags first, and minecraft: where it has none of that name.");
                toldAboutShortNamespace = true;
            }
        }
        return rules;
    }

    public static StorageIndex index(ServerLevel level) {
        return INDEXES.computeIfAbsent(level, StorageIndex::new);
    }

    /**
     * For everything the game tells the index. The game itself does so on the server thread; a mod that works on
     * chunks in parallel may not, and the index then hears of it as soon as the server thread gets to it.
     */
    public static void updateIndex(ServerLevel level, Consumer<StorageIndex> update) {
        MinecraftServer server = level.getServer();
        if (!server.isSameThread()) {
            server.execute(() -> updateIndex(level, update));
            return;
        }
        try {
            update.accept(index(level));
        } catch (RuntimeException fault) {
            Faults.report("keeping track of the chests in " + level.dimension().identifier(), fault);
        }
    }

    @Override
    public void onInitialize() {
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            TallyConfig.reload();
            rules = null;
        });
        // Sorting every item by its words takes a moment, which nobody notices now, and mistakes in the aliases show at once.
        ServerLifecycleEvents.SERVER_STARTED.register(server -> rules());
        // The recipes ask the settings whether there are ledgers, so those have to be read first.
        ServerLifecycleEvents.START_DATA_PACK_RELOAD.register((server, resources) -> reload(server));
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> {
            if (success) {
                rulesChanged(server);
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            INDEXES.clear();
            HelperNetworking.forgetRequests();
            rules = null;
            TallyConfig.forget();
        });

        ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> updateIndex(level, index -> index.chunkLoaded(chunk)));
        ServerChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> updateIndex(level, index -> index.chunkUnloaded(chunk.getPos())));
        ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((blockEntity, level) -> updateIndex(level, index -> index.added(blockEntity)));
        ServerBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((blockEntity, level) -> updateIndex(level, index -> index.removed(blockEntity)));
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof CopperGolem golem) {
                golemLoaded(golem);
            }
        });
        ServerLevelEvents.UNLOAD.register((server, level) -> INDEXES.remove(level));
        ServerTickEvents.END_LEVEL_TICK.register(level -> updateIndex(level, StorageIndex::tick));

        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> TallyCommand.register(dispatcher));
        HelperNetworking.register();
        LedgersCondition.register();
        LedgerClicks.register();
        LOGGER.info("Tally is ready.");
    }

    private static void golemLoaded(CopperGolem golem) {
        GolemSpeed.apply(golem);
        if (!SortingBehavior.isInstalled() && !toldAboutOtherBehavior) {
            LOGGER.error("Another mod replaces what copper golems do, so they don't sort with Tally.");
            toldAboutOtherBehavior = true;
        }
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
