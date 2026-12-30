package com.thenathe.tally.ledger;

import com.thenathe.tally.Faults;
import com.thenathe.tally.config.TallyConfig;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;

/**
 * The clicks that mean something else when a ledger is involved. Each is decided on the server and then kept from the
 * game, which puts the client's guess right again:
 * <ul>
 *   <li>using a ledger in the hand opens its list;</li>
 *   <li>a right-click with an empty cursor on a ledger in the inventory or in a chest opens it there;</li>
 *   <li>a left-click on an item with a ledger on the cursor puts the item on the list or takes it off.</li>
 * </ul>
 * All other clicks move a ledger like any item. Creative mode's own inventory isn't among them: there the client moves
 * items by itself and tells the server only what lies in which slot afterwards.
 */
public final class LedgerClicks {
    private static final int LEFT = 0;
    private static final int RIGHT = 1;
    private static PendingOpening pending;

    /** Tied to the tick, so an opening that another mod's code has led to and nobody has fetched is never made up for later. */
    private record PendingOpening(LedgerPlace place, int tick) {
    }

    private LedgerClicks() {
    }

    public static void register() {
        UseItemCallback.EVENT.register((player, level, hand) -> player instanceof ServerPlayer serverPlayer && useInHand(serverPlayer, hand)
                ? InteractionResult.CONSUME : InteractionResult.PASS);
    }

    private static boolean useInHand(ServerPlayer player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        // An unmodded client thinks the main hand did nothing and goes on to use the offhand. If the first has opened a
        // screen, ledger or not, the second must not open another.
        if (!TallyConfig.get().ledgers || !Ledger.is(held) || player.isSpectator() || player.containerMenu != player.inventoryMenu) {
            return false;
        }
        try {
            open(new LedgerPlace(player, player.getInventory(), held));
        } catch (RuntimeException fault) {
            Faults.report("opening a ledger", fault);
        }
        return true;
    }

    /** Whether the click was meant for a ledger. If so, the game must not act on it. */
    public static boolean take(AbstractContainerMenu menu, int slotIndex, int button, ContainerInput input, ServerPlayer player) {
        TallyConfig config = TallyConfig.get();
        if (input != ContainerInput.PICKUP || slotIndex < 0 || slotIndex >= menu.slots.size() || !config.ledgers || player.isSpectator()) {
            return false;
        }
        Slot slot = menu.slots.get(slotIndex);
        ItemStack clicked = slot.getItem();
        ItemStack carried = menu.getCarried();
        if (button == LEFT && config.ledgerQuickAdd && Ledger.is(carried) && !clicked.isEmpty() && !Ledger.is(clicked)) {
            LedgerEditing.toggle(player, carried, clicked);
            return true;
        }
        if (button == RIGHT && carried.isEmpty() && Ledger.is(clicked) && isWhereLedgersOpen(slot.container, player) && slot.allowModification(player)) {
            pending = new PendingOpening(new LedgerPlace(player, slot.container, clicked), tick(player));
            return true;
        }
        return false;
    }

    /** The player's own inventory, and blocks. Other containers may be a copy of something, where writing would be lost. */
    private static boolean isWhereLedgersOpen(Container container, Player player) {
        return container == player.getInventory() || container instanceof BaseContainerBlockEntity || container instanceof CompoundContainer;
    }

    /**
     * Opens the ledger a click has asked for. Only once the click has been dealt with, since the game goes on to compare
     * the screen it was made on. The same way as Vanilla+ Features opens shulker boxes from a slot, from which this and
     * the click it answers are adapted (PortableOpening, MIT, by the same author).
     */
    public static void openPending(ServerPlayer player) {
        PendingOpening opening = pending;
        pending = null;
        if (opening != null && opening.place().player() == player && opening.tick() == tick(player)) {
            open(opening.place());
        }
    }

    private static int tick(ServerPlayer player) {
        return player.level().getServer().getTickCount();
    }

    private static void open(LedgerPlace place) {
        Ledger.describe(place.ledger());
        // Checked again in here because the screen before closes first, and because others may keep the provider.
        place.player().openMenu(new SimpleMenuProvider(
                (containerId, inventory, viewer) -> place.isWithinReach() ? new LedgerMenu(containerId, inventory, place) : null,
                place.ledger().getHoverName()));
    }
}
