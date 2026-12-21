package com.thenathe.tally.gametest;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Survival players for game tests, joined through the player list like a real one. Their connection has no client
 * behind it: what the server sends them stays queued, so tests can read the action bar lines a vanilla client would
 * have shown.
 */
public final class TestPlayers {
    private static final Map<UUID, EmbeddedChannel> CHANNELS = new HashMap<>();

    private TestPlayers() {
    }

    /** A survival player standing at {@code position}, past the "client loaded" wait. */
    public static ServerPlayer join(GameTestHelper helper, String name, Vec3 position) {
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), name), false);
        ServerPlayer player = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        EmbeddedChannel channel = new EmbeddedChannel(connection);
        helper.getLevel().getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        CHANNELS.put(player.getUUID(), channel);
        player.setGameMode(GameType.SURVIVAL);
        moveTo(player, position);
        player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
        overlayLines(player);
        return player;
    }

    /** Puts the player on the ground at {@code position}, as a client's movement packet would. */
    public static void moveTo(ServerPlayer player, Vec3 position) {
        player.snapTo(position.x, position.y, position.z, 0, 90);
        player.level().getChunkSource().move(player);
        player.setOnGround(true);
    }

    /**
     * Puts {@code stack} in the main hand and runs one player tick, as the connection does for a real player, so
     * the tool's enchantments reach the player's attributes (Efficiency is the mining efficiency attribute).
     */
    public static void hold(ServerPlayer player, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        player.doTick();
        player.setOnGround(true);
    }

    /** Takes the players out again, so they never take part in another test. */
    public static void leave(ServerPlayer... players) {
        for (ServerPlayer player : players) {
            player.level().getServer().getPlayerList().remove(player);
            EmbeddedChannel channel = CHANNELS.remove(player.getUUID());
            if (channel != null) {
                channel.finishAndReleaseAll();
            }
        }
    }

    /** The action bar lines sent to the player since the last call, as plain text. Chat sent meanwhile is dropped. */
    public static List<String> overlayLines(ServerPlayer player) {
        return systemLines(player, true);
    }

    /** The chat lines sent to the player since the last call, as plain text. Action bar lines sent meanwhile are dropped. */
    public static List<String> chatLines(ServerPlayer player) {
        return systemLines(player, false);
    }

    private static List<String> systemLines(ServerPlayer player, boolean overlay) {
        List<String> lines = new ArrayList<>();
        for (Object message : packets(player)) {
            if (message instanceof ClientboundSystemChatPacket chat && chat.overlay() == overlay) {
                lines.add(chat.content().getString());
            }
        }
        return lines;
    }

    /** Every packet sent to the player since the last call, of any kind. */
    public static List<Object> packets(ServerPlayer player) {
        List<Object> packets = new ArrayList<>();
        EmbeddedChannel channel = CHANNELS.get(player.getUUID());
        if (channel == null) {
            return packets;
        }
        // The server may hold packets back while flushing is suspended for part of its tick; read them all.
        channel.runPendingTasks();
        channel.flushOutbound();
        Object message;
        while ((message = channel.readOutbound()) != null) {
            packets.add(message);
        }
        return packets;
    }

    /** Uses the item in the main hand on a block face, as the client's use packet would. */
    public static InteractionResult useOn(ServerPlayer player, ItemStack stack, BlockPos pos, Direction face) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos).relative(face, 0.5), face, pos, false);
        return player.gameMode.useItemOn(player, player.level(), stack, InteractionHand.MAIN_HAND, hit);
    }

}
