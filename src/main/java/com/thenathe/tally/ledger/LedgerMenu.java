package com.thenathe.tally.ledger;

import com.thenathe.tally.Faults;
import com.thenathe.tally.config.TallyConfig;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

/**
 * A ledger's list on the screen of a chest, which every client knows.
 *
 * <p><b>Nothing in here ever moves an item.</b> {@link #clicked} is the only way a client can act on a menu, and this one
 * never hands a click to the game: it takes from it which slot was meant and changes the text on the ledger. No slot is
 * written to, nothing goes on the cursor, and what the upper slots show are pictures made for the screen that no code
 * takes out. So whatever a client sends, no item can be gained or lost.
 *
 * <p>The client doesn't know that and has already moved the item on its side. The game compares what the client says it
 * has with what is there after every click, and sends back all that differs.
 *
 * <p>Not a {@code ChestMenu}, so mods that sort chests or open things in them leave it alone. Vanilla+ Features knows
 * this class by its name (docs/FOR-VANILLA-PLUS-FEATURES.md).
 */
public final class LedgerMenu extends AbstractContainerMenu {
    private static final int COLUMNS = 9;
    private static final List<MenuType<?>> TYPES = List.of(MenuType.GENERIC_9x1, MenuType.GENERIC_9x2, MenuType.GENERIC_9x3,
            MenuType.GENERIC_9x4, MenuType.GENERIC_9x5, MenuType.GENERIC_9x6);

    private final LedgerPlace place;
    private final LedgerPage page;
    private final SimpleContainer pictures;
    private List<String> shown;

    /** An upper slot. The refusals are for other mods' code; clicks never get as far as asking. */
    private static final class PictureSlot extends Slot {
        PictureSlot(SimpleContainer pictures, int slot) {
            super(pictures, slot, 8 + slot % COLUMNS * 18, 18 + slot / COLUMNS * 18, Section.CONTAINER);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }

        @Override
        public boolean mayPickup(Player player) {
            return false;
        }
    }

    LedgerMenu(int containerId, Inventory inventory, LedgerPlace place) {
        this(containerId, inventory, place, rowsFor(place.ledger()));
    }

    private LedgerMenu(int containerId, Inventory inventory, LedgerPlace place, int rows) {
        super(TYPES.get(rows - 1), containerId);
        this.place = place;
        this.page = new LedgerPage(rows * COLUMNS);
        this.pictures = new SimpleContainer(rows * COLUMNS);
        for (int slot = 0; slot < pictures.getContainerSize(); slot++) {
            addSlot(new PictureSlot(pictures, slot));
        }
        addStandardInventorySlots(inventory, 8, 31 + rows * 18);
        showList();
    }

    /** Room for the longest list the settings allow, and for a longer one from before they were changed. */
    private static int rowsFor(ItemStack ledger) {
        int items = Math.max(TallyConfig.get().ledgerSize, Ledger.read(ledger).items().size());
        return Math.ceilDiv(items, COLUMNS);
    }

    @Override
    public void clicked(int slotIndex, int button, ContainerInput input, Player player) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        if (input == ContainerInput.SWAP && button == Inventory.SLOT_OFFHAND) {
            // The offhand has no slot on this screen, so the game wouldn't notice that the client has swapped it.
            serverPlayer.connection.send(player.getInventory().createInventoryUpdatePacket(Inventory.SLOT_OFFHAND));
        }
        boolean chosen = input == ContainerInput.PICKUP || input == ContainerInput.QUICK_MOVE;
        if (!chosen || slotIndex < 0 || slotIndex >= slots.size() || !place.isWithinReach()) {
            return;
        }
        try {
            choose(slotIndex);
        } catch (RuntimeException fault) {
            Faults.report("editing a ledger", fault);
        }
    }

    /** Below, an item to put on the list; above, an entry to take off it. */
    private void choose(int slotIndex) {
        // Somebody else may have the same ledger open, so what counts is the ledger and not what this screen shows.
        showList();
        List<String> before = shown;
        if (slotIndex >= pictures.getContainerSize()) {
            ItemStack stack = slots.get(slotIndex).getItem();
            if (!stack.isEmpty()) {
                LedgerEditing.add(place.player(), place.ledger(), stack);
            }
        } else if (page.at(slotIndex) != null) {
            LedgerEditing.remove(place.player(), place.ledger(), page.at(slotIndex));
        }
        showList();
        if (!shown.equals(before)) {
            place.changed();
        }
    }

    private void showList() {
        List<String> items = Ledger.read(place.ledger()).items();
        if (items.equals(shown)) {
            return;
        }
        shown = items;
        page.show(items);
        for (int slot = 0; slot < pictures.getContainerSize(); slot++) {
            pictures.setItem(slot, page.at(slot) == null ? ItemStack.EMPTY : picture(page.at(slot)));
        }
    }

    private static ItemStack picture(String id) {
        Item item = Ledger.itemOf(id);
        ItemStack picture = new ItemStack(item == null ? Items.BARRIER : item);
        // Without this a potion would be an "Uncraftable Potion", although the entry stands for all of them.
        picture.set(DataComponents.CUSTOM_NAME, LedgerText.line("", ChatFormatting.WHITE).append(LedgerText.name(id)));
        String hint = item == null ? "No such item here. Click to remove" : "Click to remove";
        picture.set(DataComponents.LORE, new ItemLore(List.<Component>of(LedgerText.line(hint, ChatFormatting.GRAY))));
        return picture;
    }

    @Override
    public void broadcastChanges() {
        if (Ledger.is(place.ledger())) {
            showList();
        }
        super.broadcastChanges();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slotIndex) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack carried, Slot target) {
        return false;
    }

    @Override
    public boolean canDragTo(Slot slot) {
        return false;
    }

    @Override
    public boolean stillValid(Player player) {
        return TallyConfig.get().ledgers && place.isWithinReach();
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (player instanceof ServerPlayer serverPlayer && !serverPlayer.hasDisconnected()) {
            // A click that arrived after the ledger was gone has been dropped without an answer. This is one.
            serverPlayer.inventoryMenu.sendAllDataToRemote();
        }
    }
}
