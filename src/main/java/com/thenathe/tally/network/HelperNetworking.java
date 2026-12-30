package com.thenathe.tally.network;

import com.google.gson.Gson;
import com.thenathe.tally.Tally;
import com.thenathe.tally.config.TallyConfig;
import com.thenathe.tally.ledger.Ledger;
import com.thenathe.tally.rules.Groups;
import com.thenathe.tally.rules.RuleCompiler;
import com.thenathe.tally.storage.Storage;
import com.thenathe.tally.storage.StorageIndex;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * What the optional sign helper on a client is told. Nothing is sent to a client that hasn't said it understands it,
 * so vanilla clients never see any of this.
 */
public final class HelperNetworking {
    private static final Logger LOGGER = LoggerFactory.getLogger(Tally.ID);
    private static final Gson GSON = new Gson();
    private static final int MAX_JSON_LENGTH = 1 << 17;
    private static final int MAX_LINES_PER_CHEST = 64;
    private static final int MAX_NEARBY_CHESTS = 32;
    private static final int TICKS_BETWEEN_REQUESTS = 10;
    private static final double EXTRA_REACH = 4.0;
    private static final Map<UUID, Long> LAST_REQUEST = new HashMap<>();

    /**
     * The part of the server's settings that decides what a sign means.
     *
     * @param groups what {@code #name} can mean there; missing from servers with a Tally older than 0.1.4
     */
    public record Settings(boolean signRules, TallyConfig.Barrels barrels, List<String> ignoredWords, Map<String, List<String>> aliases,
                           Groups groups) {
        public static Settings of(TallyConfig config) {
            return new Settings(config.enabled && config.signRules, config.barrels, config.ignoredWords, config.aliases,
                    Groups.builtIn(config.ownAliases()));
        }
    }

    public record SettingsPayload(String json) implements CustomPacketPayload {
        public static final Type<SettingsPayload> TYPE = new Type<>(Tally.id("settings"));
        static final StreamCodec<RegistryFriendlyByteBuf, SettingsPayload> CODEC =
                ByteBufCodecs.stringUtf8(MAX_JSON_LENGTH).<RegistryFriendlyByteBuf>cast().map(SettingsPayload::new, SettingsPayload::json);

        public Settings settings() {
            return GSON.fromJson(json, Settings.class);
        }

        @Override
        public Type<SettingsPayload> type() {
            return TYPE;
        }
    }

    /** The player opened a sign on a chest and would like to know about the other signed chests around it. */
    public record NearbyRequest(BlockPos sign) implements CustomPacketPayload {
        public static final Type<NearbyRequest> TYPE = new Type<>(Tally.id("nearby_request"));
        static final StreamCodec<RegistryFriendlyByteBuf, NearbyRequest> CODEC =
                BlockPos.STREAM_CODEC.<RegistryFriendlyByteBuf>cast().map(NearbyRequest::new, NearbyRequest::sign);

        @Override
        public Type<NearbyRequest> type() {
            return TYPE;
        }
    }

    /** @param chests the sign lines of each other chest with a rule in range, nearest first */
    public record NearbyRules(BlockPos sign, List<List<String>> chests) implements CustomPacketPayload {
        public static final Type<NearbyRules> TYPE = new Type<>(Tally.id("nearby_rules"));
        static final StreamCodec<RegistryFriendlyByteBuf, NearbyRules> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, NearbyRules::sign,
                ByteBufCodecs.stringUtf8(RuleCompiler.MAX_LINE_LENGTH).apply(ByteBufCodecs.list(MAX_LINES_PER_CHEST)).apply(ByteBufCodecs.list(MAX_NEARBY_CHESTS)),
                NearbyRules::chests,
                NearbyRules::new);

        @Override
        public Type<NearbyRules> type() {
            return TYPE;
        }
    }

    /** What the ledgers in the sign's own chest add to it, as lines of a sign. Not sent if there are none. */
    public record LedgerLines(BlockPos sign, List<String> lines) implements CustomPacketPayload {
        public static final Type<LedgerLines> TYPE = new Type<>(Tally.id("ledger_lines"));
        static final StreamCodec<RegistryFriendlyByteBuf, LedgerLines> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, LedgerLines::sign,
                ByteBufCodecs.stringUtf8(RuleCompiler.MAX_LINE_LENGTH).apply(ByteBufCodecs.list(MAX_LINES_PER_CHEST)), LedgerLines::lines,
                LedgerLines::new);

        @Override
        public Type<LedgerLines> type() {
            return TYPE;
        }
    }

    private HelperNetworking() {
    }

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(SettingsPayload.TYPE, SettingsPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(NearbyRules.TYPE, NearbyRules.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(LedgerLines.TYPE, LedgerLines.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(NearbyRequest.TYPE, NearbyRequest.CODEC);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> sendSettings(handler.player));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> LAST_REQUEST.remove(handler.player.getUUID()));
        ServerPlayNetworking.registerGlobalReceiver(NearbyRequest.TYPE, (request, context) -> answer(context.player(), request.sign()));
    }

    /** The tick count they are compared with starts again with the next server, which in single player is the next world. */
    public static void forgetRequests() {
        LAST_REQUEST.clear();
    }

    public static void sendSettingsToAll(MinecraftServer server) {
        server.getPlayerList().getPlayers().forEach(HelperNetworking::sendSettings);
    }

    private static void sendSettings(ServerPlayer player) {
        if (!ServerPlayNetworking.canSend(player, SettingsPayload.TYPE)) {
            return;
        }
        String json = GSON.toJson(Settings.of(TallyConfig.get()));
        if (json.length() > MAX_JSON_LENGTH) {
            LOGGER.warn("The alias table is too large to send, so {} won't see the sign helper", player.getPlainTextName());
            return;
        }
        ServerPlayNetworking.send(player, new SettingsPayload(json));
    }

    private static void answer(ServerPlayer player, BlockPos signPos) {
        ServerLevel level = player.level();
        Long last = LAST_REQUEST.get(player.getUUID());
        long now = level.getServer().getTickCount();
        boolean tooSoon = last != null && now - last < TICKS_BETWEEN_REQUESTS;
        if (tooSoon || !player.isWithinBlockInteractionRange(signPos, EXTRA_REACH) || !ServerPlayNetworking.canSend(player, NearbyRules.TYPE)) {
            return;
        }
        LAST_REQUEST.put(player.getUUID(), now);
        if (level.getBlockEntity(signPos) instanceof SignBlockEntity sign) {
            ServerPlayNetworking.send(player, new NearbyRules(signPos, nearbyRules(level, sign)));
            List<String> ledgerLines = ledgerLines(Tally.index(level).destinationOf(sign));
            if (!ledgerLines.isEmpty() && ServerPlayNetworking.canSend(player, LedgerLines.TYPE)) {
                ServerPlayNetworking.send(player, new LedgerLines(signPos, ledgerLines));
            }
        }
    }

    private static List<String> ledgerLines(Storage chest) {
        if (chest == null || !TallyConfig.get().ledgers) {
            return List.of();
        }
        return chest.ledgers().stream()
                .flatMap(ledger -> Stream.concat(namedRule(ledger), ledger.listLines().stream()))
                .limit(MAX_LINES_PER_CHEST)
                .toList();
    }

    private static Stream<String> namedRule(Ledger ledger) {
        return Tally.rules().rule(ledger.ruleLines()).isRule() ? ledger.ruleLines().stream() : Stream.empty();
    }

    private static List<List<String>> nearbyRules(ServerLevel level, SignBlockEntity sign) {
        TallyConfig config = TallyConfig.get();
        StorageIndex index = Tally.index(level);
        Storage own = index.destinationOf(sign);
        List<Storage> storages = index.near(sign.getBlockPos(), config.searchRadius, config.verticalSearchRadius);
        if (own == null || storages == null) {
            return List.of();
        }
        return storages.stream()
                .filter(storage -> storage.rule() != null && storage.isDestination() && !storage.pos().equals(own.pos()))
                .sorted(Comparator.comparingDouble(storage -> storage.pos().distSqr(own.pos())))
                .map(storage -> writtenLines(storage.rule().lines()))
                .filter(lines -> lines.size() <= MAX_LINES_PER_CHEST && lines.stream().allMatch(line -> line.length() <= RuleCompiler.MAX_LINE_LENGTH))
                .limit(MAX_NEARBY_CHESTS)
                .toList();
    }

    private static List<String> writtenLines(List<String> lines) {
        return RuleCompiler.statements(lines).stream().map(RuleCompiler.Statement::text).filter(text -> !text.isBlank()).toList();
    }
}
