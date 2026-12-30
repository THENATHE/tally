package com.thenathe.tally.gametest;

import com.thenathe.tally.config.TallyConfig;
import com.thenathe.tally.ledger.Ledger;
import com.thenathe.tally.ledger.LedgerMenu;
import com.thenathe.tally.ledger.TestLedgers;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMaps;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.HashedStack;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Making, editing and clearing ledgers, with the packets an unmodded client sends. */
public class LedgerScreenGameTests {
    private static final int LEFT = 0;
    private static final int RIGHT = 1;
    /** Where the player's inventory starts on a screen of six rows. */
    private static final int LARGE_SCREEN = 54;
    private static final int[] BUTTONS = {-1, 0, 1, 2, 3, 4, 5, 6, 8, 9, 10, 40, 41};

    private static void withPlayer(GameTestHelper helper, BiConsumer<Yard, ServerPlayer> test) {
        Yard yard = Yard.open(helper);
        ServerPlayer player = TestPlayers.join(helper, "Scribe", Vec3.atBottomCenterOf(yard.at(5, 0, 7)));
        try {
            test.accept(yard, player);
        } finally {
            player.getInventory().clearContent();
            TestPlayers.leave(player);
        }
    }

    /** A click as a client reports it, which believes that it emptied the slot and has nothing on the cursor. */
    private static void click(ServerPlayer player, int slot, int button, ContainerInput input) {
        AbstractContainerMenu menu = player.containerMenu;
        Int2ObjectMap<HashedStack> guess = slot < 0 ? Int2ObjectMaps.emptyMap() : new Int2ObjectOpenHashMap<>(new int[] {slot}, new HashedStack[] {HashedStack.EMPTY});
        player.connection.handleContainerClick(new ServerboundContainerClickPacket(
                menu.containerId, menu.getStateId(), (short) slot, (byte) button, input, guess, HashedStack.EMPTY));
    }

    private static void use(ServerPlayer player, InteractionHand hand) {
        player.connection.handleUseItem(new ServerboundUseItemPacket(hand, 0, player.getYRot(), player.getXRot()));
    }

    private static List<String> listOf(ItemStack ledger) {
        return Ledger.read(ledger).items();
    }

    private static ItemStack result(Yard yard, ItemStack... grid) {
        CraftingInput input = CraftingInput.of(3, 3, List.of(grid));
        return yard.level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, yard.level)
                .map(recipe -> recipe.value().assemble(input))
                .orElse(ItemStack.EMPTY);
    }

    private static ItemStack[] ring(Item around, ItemStack middle) {
        List<ItemStack> grid = new ArrayList<>(Collections.nCopies(9, new ItemStack(around)));
        grid.set(4, middle);
        return grid.toArray(ItemStack[]::new);
    }

    private static ItemStack[] alone(ItemStack stack) {
        List<ItemStack> grid = new ArrayList<>(Collections.nCopies(9, ItemStack.EMPTY));
        grid.set(7, stack);
        return grid.toArray(ItemStack[]::new);
    }

    @GameTest(environment = "tally:ledger_recipe")
    public void aLedgerIsCraftedAndTurnedBackIntoABook(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        ItemStack crafted = result(yard, ring(Items.COPPER_INGOT, new ItemStack(Items.BOOK)));
        helper.assertTrue(Ledger.is(crafted), "eight copper ingots around a book make " + crafted);
        helper.assertTrue(ItemStack.matches(crafted, Ledger.blank()), "the recipe gives " + crafted.getComponentsPatch() + ", a new ledger is " + Ledger.blank().getComponentsPatch());
        helper.assertValueEqual(crafted.getMaxStackSize(), 1, "ledgers on a stack");
        helper.assertTrue(result(yard, alone(TestLedgers.listing(Items.DIRT))).is(Items.BOOK), "a ledger doesn't make a book");
        helper.assertTrue(result(yard, alone(new ItemStack(Items.ENCHANTED_BOOK))).isEmpty(), "an ordinary enchanted book makes something");
        helper.assertTrue(result(yard, ring(Items.COPPER_INGOT, Ledger.blank())).isEmpty(), "a ledger passes for a book in its own recipe");
        helper.succeed();
    }

    @GameTest(environment = "tally:ledger_edit")
    public void clicksInTheScreenEditTheList(GameTestHelper helper) {
        withPlayer(helper, (yard, player) -> {
            ItemStack ledger = Ledger.blank();
            player.getInventory().setItem(0, ledger);
            player.getInventory().setItem(9, new ItemStack(Items.IRON_INGOT, 30));
            player.getInventory().setItem(10, new ItemStack(Items.POTION));
            TestPlayers.packets(player);
            use(player, InteractionHand.MAIN_HAND);
            helper.assertTrue(player.containerMenu instanceof LedgerMenu, "using a ledger opens " + player.containerMenu);
            helper.assertTrue(TestPlayers.packets(player).stream().anyMatch(ClientboundOpenScreenPacket.class::isInstance), "no screen for the client");
            use(player, InteractionHand.OFF_HAND);

            click(player, LARGE_SCREEN, LEFT, ContainerInput.PICKUP);
            helper.assertValueEqual(listOf(ledger), List.of("minecraft:iron_ingot"), "list");
            List<Object> answer = TestPlayers.packets(player);
            helper.assertTrue(answer.stream().anyMatch(packet -> packet instanceof ClientboundContainerSetSlotPacket set
                    && set.getSlot() == LARGE_SCREEN && set.getItem().getCount() == 30), "the client isn't told that the iron is still there: " + answer);
            click(player, LARGE_SCREEN + 1, LEFT, ContainerInput.QUICK_MOVE);
            helper.assertValueEqual(TestPlayers.overlayLines(player).getLast(), "Potion added, 2 items on the list", "action bar");
            click(player, LARGE_SCREEN, RIGHT, ContainerInput.PICKUP);
            helper.assertValueEqual(TestPlayers.overlayLines(player).getLast(), "Iron Ingot is on the list already", "action bar");
            click(player, LARGE_SCREEN + 27, LEFT, ContainerInput.PICKUP);
            helper.assertValueEqual(listOf(ledger), List.of("minecraft:iron_ingot", "minecraft:potion"), "list after clicking the ledger itself");

            // The second half of a double click must not take the next entry too.
            click(player, 0, LEFT, ContainerInput.PICKUP);
            click(player, 0, LEFT, ContainerInput.PICKUP);
            helper.assertValueEqual(listOf(ledger), List.of("minecraft:potion"), "list after a double click");
            helper.assertTrue(player.containerMenu.getSlot(1).getItem().is(Items.POTION), "the next entry moved");
            helper.assertValueEqual(player.getInventory().countItem(Items.IRON_INGOT), 30, "iron");

            player.closeContainer();
            TallyConfig config = TallyConfig.get();
            config.ledgerSize = 1;
            Yard.use(helper, config);
            use(player, InteractionHand.MAIN_HAND);
            helper.assertValueEqual(player.containerMenu.slots.size(), 9 + 36, "slots of a screen for one item");
            click(player, 9, LEFT, ContainerInput.PICKUP);
            helper.assertValueEqual(listOf(ledger), List.of("minecraft:potion"), "list that is full");
            helper.succeed();
        });
    }

    /** Every kind of click, on every slot, with every button there is and some there aren't. */
    @GameTest(environment = "tally:ledger_clicks")
    public void noClickInTheScreenMovesAnItem(GameTestHelper helper) {
        withPlayer(helper, (yard, player) -> {
            Inventory inventory = player.getInventory();
            List<Item> items = List.of(Items.DIRT, Items.DIAMOND, Items.EGG, Items.POTION, Items.SHULKER_BOX, Items.BUNDLE);
            for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot += 2) {
                Item item = items.get(slot / 2 % items.size());
                inventory.setItem(slot, new ItemStack(item, Math.min(7, item.getDefaultMaxStackSize())));
            }
            inventory.setItem(Inventory.SLOT_OFFHAND, new ItemStack(Items.TOTEM_OF_UNDYING));
            ItemStack ledger = TestLedgers.listing(Items.DIAMOND, Items.EMERALD, Items.NETHERITE_BLOCK);
            inventory.setItem(4, ledger);
            inventory.setSelectedSlot(4);
            List<ItemStack> before = copyOf(inventory);
            for (GameType mode : List.of(GameType.SURVIVAL, GameType.CREATIVE)) {
                player.setGameMode(mode);
                use(player, InteractionHand.MAIN_HAND);
                helper.assertTrue(player.containerMenu instanceof LedgerMenu, "the ledger doesn't open in " + mode);
                for (ContainerInput input : ContainerInput.values()) {
                    for (int button : BUTTONS) {
                        click(player, -999, button, input);
                        click(player, -1, button, input);
                        for (int slot = 0; slot < player.containerMenu.slots.size(); slot++) {
                            click(player, slot, button, input);
                        }
                        assertUntouched(helper, player, before, input + " with button " + button + " in " + mode);
                    }
                }
                player.closeContainer();
                assertUntouched(helper, player, before, "closing in " + mode);
            }
            helper.assertTrue(inventory.getItem(4) == ledger, "the ledger was replaced");
            helper.assertValueEqual(yard.totalOfAll(), 0, "items lying around");
            helper.succeed();
        });
    }

    private static List<ItemStack> copyOf(Inventory inventory) {
        List<ItemStack> copy = new ArrayList<>();
        inventory.forEach(stack -> copy.add(stack.copy()));
        return copy;
    }

    private static void assertUntouched(GameTestHelper helper, ServerPlayer player, List<ItemStack> before, String after) {
        helper.assertTrue(player.containerMenu.getCarried().isEmpty(), "something is on the cursor after " + after);
        for (int slot = 0; slot < before.size(); slot++) {
            ItemStack now = player.getInventory().getItem(slot);
            boolean same = Ledger.is(before.get(slot)) ? Ledger.is(now) && now.getCount() == 1 : ItemStack.matches(before.get(slot), now);
            helper.assertTrue(same, "slot " + slot + " went from " + before.get(slot) + " to " + now + " after " + after);
        }
    }

    @GameTest(environment = "tally:ledger_in_chest", maxTicks = 200)
    public void aLedgerOpensInAChestForSeveralAndClosesWhenItIsGone(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        ItemStack ledger = Ledger.blank();
        BlockPos chest = yard.chest(5, 0, 5, new ItemStack(Items.STONE, 5), ledger);
        ServerPlayer first = TestPlayers.join(helper, "First", Vec3.atBottomCenterOf(yard.at(5, 0, 7)));
        ServerPlayer second = TestPlayers.join(helper, "Second", Vec3.atBottomCenterOf(yard.at(6, 0, 7)));
        boolean ready = false;
        try {
            for (ServerPlayer player : List.of(first, second)) {
                player.getInventory().setItem(9, new ItemStack(player == first ? Items.DIRT : Items.SAND, 3));
                player.openMenu((MenuProvider) yard.level.getBlockEntity(chest));
                click(player, 0, RIGHT, ContainerInput.PICKUP);
                helper.assertFalse(player.containerMenu instanceof LedgerMenu, "a stone opens");
                click(player, 0, LEFT, ContainerInput.PICKUP);
                click(player, 1, RIGHT, ContainerInput.PICKUP);
                helper.assertTrue(player.containerMenu instanceof LedgerMenu, "the ledger doesn't open in the chest");
            }
            click(first, LARGE_SCREEN, LEFT, ContainerInput.PICKUP);
            click(second, LARGE_SCREEN, LEFT, ContainerInput.PICKUP);
            helper.assertValueEqual(listOf(ledger), List.of("minecraft:dirt", "minecraft:sand"), "list written by two");
            helper.assertTrue(yard.index().at(chest).accepts(Items.SAND), "golems haven't noticed the change");
            first.containerMenu.broadcastChanges();
            helper.assertTrue(first.containerMenu.getSlot(1).getItem().is(Items.SAND), "the first doesn't see what the second wrote");
            helper.assertValueEqual(yard.count(chest, Items.STONE) + first.getInventory().countItem(Items.STONE) + second.getInventory().countItem(Items.STONE), 5, "stone");

            ItemStack takenOut = yard.open(chest).removeItem(1, 1);
            click(first, 0, LEFT, ContainerInput.PICKUP);
            helper.assertValueEqual(listOf(takenOut), List.of("minecraft:dirt", "minecraft:sand"), "list after the ledger was taken out");
            ready = true;
        } finally {
            if (!ready) {
                TestPlayers.leave(first, second);
            }
        }
        helper.runAfterDelay(5, () -> {
            try {
                helper.assertTrue(first.containerMenu == first.inventoryMenu && second.containerMenu == second.inventoryMenu, "the screens stay open without a ledger");
                helper.succeed();
            } finally {
                TestPlayers.leave(first, second);
            }
        });
    }

    @GameTest(environment = "tally:ledger_quick_add")
    public void aLedgerOnTheCursorTakesUpWhatItIsClickedOn(GameTestHelper helper) {
        withPlayer(helper, (yard, player) -> {
            BlockPos chest = yard.chest(5, 0, 5, new ItemStack(Items.STONE, 5), new ItemStack(Items.DIRT, 6));
            player.openMenu((MenuProvider) yard.level.getBlockEntity(chest));
            ItemStack ledger = Ledger.blank();
            player.containerMenu.setCarried(ledger);
            click(player, 0, LEFT, ContainerInput.PICKUP);
            click(player, 1, LEFT, ContainerInput.PICKUP);
            helper.assertValueEqual(listOf(ledger), List.of("minecraft:stone", "minecraft:dirt"), "list");
            click(player, 0, LEFT, ContainerInput.PICKUP);
            helper.assertValueEqual(listOf(ledger), List.of("minecraft:dirt"), "list after a second click on the stone");
            helper.assertTrue(player.containerMenu.getCarried() == ledger, "the ledger left the cursor");
            helper.assertValueEqual(yard.count(chest, Items.STONE), 5, "stone");
            helper.assertValueEqual(yard.count(chest, Items.DIRT), 6, "dirt");

            TallyConfig config = TallyConfig.get();
            config.ledgerQuickAdd = false;
            Yard.use(helper, config);
            click(player, 0, LEFT, ContainerInput.PICKUP);
            helper.assertTrue(player.containerMenu.getCarried().is(Items.STONE), "a click still writes with quick add switched off");
            click(player, 0, LEFT, ContainerInput.PICKUP);
            config.ledgerQuickAdd = true;
            Yard.use(helper, config);

            click(player, 1, RIGHT, ContainerInput.PICKUP);
            helper.assertTrue(player.containerMenu.getCarried().is(Items.DIRT) && Ledger.is(yard.open(chest).getItem(1)), "a right-click doesn't swap");
            click(player, 8, LEFT, ContainerInput.PICKUP);
            click(player, 1, LEFT, ContainerInput.PICKUP);
            click(player, 10, LEFT, ContainerInput.PICKUP);
            helper.assertTrue(player.containerMenu.getCarried().isEmpty() && Ledger.is(yard.open(chest).getItem(10)), "a ledger can't be put down");
            helper.succeed();
        });
    }

    @GameTest(environment = "tally:ledger_grindstone")
    public void theGrindstoneClearsTheList(GameTestHelper helper) {
        withPlayer(helper, (yard, player) -> {
            BlockPos block = yard.at(5, 0, 5);
            yard.level.setBlockAndUpdate(block, Blocks.GRINDSTONE.defaultBlockState());
            GrindstoneMenu grindstone = new GrindstoneMenu(1, player.getInventory(), ContainerLevelAccess.create(yard.level, block));
            player.containerMenu = grindstone;
            helper.assertTrue(grindstone.getSlot(0).mayPlace(Ledger.blank()) && grindstone.getSlot(1).mayPlace(Ledger.blank()), "a ledger doesn't go in");
            helper.assertFalse(grindstone.getSlot(0).mayPlace(new ItemStack(Items.BOOK)), "a book goes in");
            grindstone.getSlot(0).set(TestLedgers.named("Metals", Items.IRON_INGOT));
            ItemStack cleared = grindstone.getSlot(2).getItem();
            helper.assertTrue(Ledger.is(cleared) && listOf(cleared).isEmpty(), "the grindstone gives " + cleared);
            helper.assertValueEqual(cleared.getHoverName().getString(), "Metals", "name");
            click(player, 2, LEFT, ContainerInput.PICKUP);
            helper.assertTrue(Ledger.is(grindstone.getCarried()) && grindstone.getSlot(0).getItem().isEmpty(), "taking it out leaves the old one");
            grindstone.setCarried(ItemStack.EMPTY);

            grindstone.getSlot(0).set(Ledger.blank());
            helper.assertTrue(grindstone.getSlot(2).getItem().isEmpty(), "there is something to clear on an empty ledger");
            grindstone.getSlot(1).set(TestLedgers.listing(Items.DIRT));
            helper.assertTrue(grindstone.getSlot(2).getItem().isEmpty(), "two ledgers become one");
            grindstone.getSlot(0).set(ItemStack.EMPTY);
            grindstone.getSlot(1).set(ItemStack.EMPTY);
            player.containerMenu = player.inventoryMenu;
            helper.succeed();
        });
    }

    @GameTest(environment = "tally:ledger_anvil")
    public void anAnvilOnlyNamesALedgerAndTheGrindstoneTakesEnchantmentsOff(GameTestHelper helper) {
        withPlayer(helper, (yard, player) -> {
            BlockPos block = yard.at(5, 0, 5);
            yard.level.setBlockAndUpdate(block, Blocks.ANVIL.defaultBlockState());
            player.giveExperienceLevels(30);
            AnvilMenu anvil = new AnvilMenu(1, player.getInventory(), ContainerLevelAccess.create(yard.level, block));
            player.containerMenu = anvil;
            anvil.getSlot(0).set(TestLedgers.listing(Items.DIRT));
            anvil.setItemName("#spruce -#logs");
            click(player, AnvilMenu.RESULT_SLOT, LEFT, ContainerInput.PICKUP);
            ItemStack named = anvil.getCarried();
            helper.assertTrue(Ledger.is(named), "the anvil gives " + named);
            helper.assertValueEqual(Ledger.read(named), new Ledger(List.of("minecraft:dirt"), "#spruce -#logs"), "ledger named on the anvil");
            BlockPos chest = yard.chest(8, 0, 5, named.copy());
            helper.assertTrue(yard.index().at(chest).accepts(Items.SPRUCE_PLANKS), "the name from the anvil is no rule");
            helper.assertFalse(yard.index().at(chest).accepts(Items.SPRUCE_LOG), "what the name leaves out goes in");

            // To the game a ledger is an enchanted book, which would take up the enchantments of another one.
            ItemStack sharpness = new ItemStack(Items.ENCHANTED_BOOK);
            ItemEnchantments.Mutable enchantments = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
            enchantments.set(yard.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS), 5);
            sharpness.set(DataComponents.STORED_ENCHANTMENTS, enchantments.toImmutable());
            anvil.setCarried(ItemStack.EMPTY);
            assertNoResult(helper, anvil, named, sharpness, "a ledger and an enchanted book");
            assertNoResult(helper, anvil, sharpness, named, "an enchanted book and a ledger");
            assertNoResult(helper, anvil, named, Ledger.blank(), "two ledgers");
            assertNoResult(helper, anvil, new ItemStack(Items.IRON_SWORD), named, "a sword and a ledger");
            anvil.getSlot(AnvilMenu.INPUT_SLOT).set(new ItemStack(Items.IRON_SWORD));
            anvil.getSlot(AnvilMenu.ADDITIONAL_SLOT).set(sharpness);
            helper.assertTrue(anvil.getSlot(AnvilMenu.RESULT_SLOT).getItem().isEnchanted(), "an ordinary book no longer enchants a sword");
            anvil.getSlot(AnvilMenu.INPUT_SLOT).set(ItemStack.EMPTY);
            anvil.getSlot(AnvilMenu.ADDITIONAL_SLOT).set(ItemStack.EMPTY);

            // One that got enchantments before anvils refused can still be cleaned.
            ItemStack enchanted = named.copy();
            enchanted.set(DataComponents.STORED_ENCHANTMENTS, enchantments.toImmutable());

            yard.level.setBlockAndUpdate(block, Blocks.GRINDSTONE.defaultBlockState());
            GrindstoneMenu grindstone = new GrindstoneMenu(2, player.getInventory(), ContainerLevelAccess.create(yard.level, block));
            player.containerMenu = grindstone;
            grindstone.getSlot(0).set(enchanted);
            click(player, 2, LEFT, ContainerInput.PICKUP);
            ItemStack ground = grindstone.getCarried();
            helper.assertTrue(Ledger.is(ground) && listOf(ground).isEmpty(), "the grindstone gives " + ground);
            helper.assertFalse(isEnchanted(ground), "the enchantment is still there, to be paid for again");
            helper.assertValueEqual(Ledger.read(ground).rule(), "#spruce -#logs", "name");
            grindstone.setCarried(ItemStack.EMPTY);
            grindstone.getSlot(0).set(ground);
            helper.assertTrue(grindstone.getSlot(2).getItem().isEmpty(), "there is something left to grind off");

            ItemStack onlyEnchanted = Ledger.blank();
            onlyEnchanted.set(DataComponents.STORED_ENCHANTMENTS, enchantments.toImmutable());
            grindstone.getSlot(0).set(onlyEnchanted);
            ItemStack plain = grindstone.getSlot(2).getItem();
            helper.assertTrue(Ledger.is(plain) && !isEnchanted(plain), "an enchanted ledger without a list becomes " + plain);

            TallyConfig config = TallyConfig.get();
            config.ledgers = false;
            Yard.use(helper, config);
            helper.assertFalse(grindstone.getSlot(0).mayPlace(TestLedgers.listing(Items.DIRT)), "a ledger goes in while ledgers are off");
            for (ItemStack ledger : List.of(TestLedgers.listing(Items.DIRT), enchanted)) {
                grindstone.getSlot(0).set(ledger.copy());
                helper.assertTrue(grindstone.getSlot(2).getItem().isEmpty(), "the grindstone changes a ledger while ledgers are off");
            }
            grindstone.getSlot(0).set(ItemStack.EMPTY);
            player.containerMenu = player.inventoryMenu;
            helper.succeed();
        });
    }

    /** With a new name typed in as well, which is what lets the game use up a book that adds nothing. */
    private static void assertNoResult(GameTestHelper helper, AnvilMenu anvil, ItemStack first, ItemStack second, String what) {
        anvil.getSlot(AnvilMenu.INPUT_SLOT).set(first.copy());
        anvil.getSlot(AnvilMenu.ADDITIONAL_SLOT).set(second.copy());
        anvil.setItemName("Another name for " + what);
        ItemStack result = anvil.getSlot(AnvilMenu.RESULT_SLOT).getItem();
        helper.assertTrue(result.isEmpty() && anvil.getCost() == 0, "the anvil makes " + result + " of " + what);
        anvil.getSlot(AnvilMenu.INPUT_SLOT).set(ItemStack.EMPTY);
        anvil.getSlot(AnvilMenu.ADDITIONAL_SLOT).set(ItemStack.EMPTY);
    }

    private static boolean isEnchanted(ItemStack stack) {
        return !stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY).isEmpty();
    }
}
