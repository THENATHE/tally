package com.thenathe.tally.client;

import com.thenathe.tally.network.HelperNetworking;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;

/** The optional client half: help with writing rule signs, on servers that run Tally. */
public final class TallyClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(HelperNetworking.SettingsPayload.TYPE, (payload, context) -> ServerRules.received(payload));
        ClientPlayNetworking.registerGlobalReceiver(HelperNetworking.NearbyRules.TYPE, (payload, context) -> SignHelper.nearbyRulesReceived(payload));
        ClientPlayNetworking.registerGlobalReceiver(HelperNetworking.LedgerLines.TYPE, (payload, context) -> SignHelper.ledgerLinesReceived(payload));
        ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> client.execute(ServerRules::forget));
        CommonLifecycleEvents.TAGS_LOADED.register((registries, client) -> {
            if (client) {
                ServerRules.tagsChanged();
            }
        });
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof AbstractSignEditScreen signScreen) {
                SignHelper.attach(signScreen);
            }
        });
    }
}
