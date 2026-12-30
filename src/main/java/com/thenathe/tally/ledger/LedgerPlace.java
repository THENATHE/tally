package com.thenathe.tally.ledger;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * A ledger somebody is editing and where it lies: in the player's inventory or in a chest that was open.
 *
 * <p>The ledger is known by the stack object itself, never by its slot. Editing only changes what is written on that
 * stack, so it doesn't matter if it is moved within the container meanwhile, and once it is gone nothing is written.
 */
final class LedgerPlace {
    private final ServerPlayer player;
    private final Container container;
    private final ItemStack ledger;
    private final Level level;

    LedgerPlace(ServerPlayer player, Container container, ItemStack ledger) {
        this.player = player;
        this.container = container;
        this.ledger = ledger;
        this.level = player.level();
    }

    ServerPlayer player() {
        return player;
    }

    ItemStack ledger() {
        return ledger;
    }

    /** Whether the ledger is still in there and the player can still get at it. */
    boolean isWithinReach() {
        if (!player.isAlive() || player.isRemoved() || player.isSpectator() || player.level() != level
                || !Ledger.is(ledger) || !container.stillValid(player)) {
            return false;
        }
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            if (container.getItem(slot) == ledger) {
                return true;
            }
        }
        return false;
    }

    /** Has the container saved. For a chest this is also what tells the golems. */
    void changed() {
        container.setChanged();
    }
}
