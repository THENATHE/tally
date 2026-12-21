package com.thenathe.tally.qa;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;

/** Every system line the server sends, action bar or chat, as plain text, for the scenarios to check. */
public final class QaMessages implements ClientModInitializer {
    private static final List<String> OVERLAY = new ArrayList<>();
    private static final List<String> CHAT = new ArrayList<>();

    @Override
    public void onInitializeClient() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            synchronized (OVERLAY) {
                (overlay ? OVERLAY : CHAT).add(message.getString());
            }
        });
    }

    /** The action bar lines received since the last call. */
    static List<String> takeOverlay() {
        synchronized (OVERLAY) {
            List<String> lines = new ArrayList<>(OVERLAY);
            OVERLAY.clear();
            return lines;
        }
    }

    static List<String> chat() {
        synchronized (OVERLAY) {
            return new ArrayList<>(CHAT);
        }
    }
}
