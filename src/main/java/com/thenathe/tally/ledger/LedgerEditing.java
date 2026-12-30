package com.thenathe.tally.ledger;

import com.thenathe.tally.config.TallyConfig;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

/**
 * Puts items on a ledger's list and takes them off, and tells the player by sound and above the hotbar. An entry is a kind
 * of item, whatever its components: chests are matched by item everywhere in Tally, on signs as well, so a potion on the
 * list stands for all potions and an enchanted book for all enchanted books.
 */
final class LedgerEditing {
    private LedgerEditing() {
    }

    static void add(ServerPlayer player, ItemStack ledger, ItemStack example) {
        List<String> items = new ArrayList<>(Ledger.read(ledger).items());
        String id = Ledger.idOf(example.getItem());
        if (Ledger.is(example)) {
            refuse(player, Component.literal("Golems never carry a ledger, so it can't be on a list"));
        } else if (items.contains(id)) {
            refuse(player, Component.empty().append(LedgerText.name(id)).append(" is on the list already"));
        } else if (items.size() >= TallyConfig.get().ledgerSize) {
            refuse(player, Component.literal("This ledger is full: " + items.size() + " items"));
        } else {
            items.add(id);
            Ledger.write(ledger, items);
            tell(player, LedgerText.name(id), " added, ", items.size());
            play(player, SoundEvents.BUNDLE_INSERT);
        }
    }

    static void remove(ServerPlayer player, ItemStack ledger, String id) {
        List<String> items = new ArrayList<>(Ledger.read(ledger).items());
        if (items.remove(id)) {
            Ledger.write(ledger, items);
            tell(player, LedgerText.name(id), " removed, ", items.size());
            play(player, SoundEvents.BUNDLE_REMOVE_ONE);
        }
    }

    /** On the list if it wasn't, off it if it was. */
    static void toggle(ServerPlayer player, ItemStack ledger, ItemStack example) {
        String id = Ledger.idOf(example.getItem());
        if (Ledger.read(ledger).items().contains(id)) {
            remove(player, ledger, id);
        } else {
            add(player, ledger, example);
        }
    }

    private static void tell(ServerPlayer player, Component item, String what, int count) {
        String total = count == 1 ? "1 item on the list" : count + " items on the list";
        player.sendOverlayMessage(Component.empty().append(item).append(what + total));
    }

    private static void refuse(ServerPlayer player, Component why) {
        player.sendOverlayMessage(why);
        play(player, SoundEvents.BUNDLE_INSERT_FAIL);
    }

    /** Only for the player, like the sound of a bundle. */
    private static void play(ServerPlayer player, SoundEvent sound) {
        player.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), SoundSource.PLAYERS,
                player.getX(), player.getY(), player.getZ(), 0.8F, 1.0F, player.getRandom().nextLong()));
    }
}
