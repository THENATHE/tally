package com.thenathe.tally.gametest;

import com.thenathe.tally.config.TallyConfig;
import com.thenathe.tally.ledger.Ledger;
import com.thenathe.tally.ledger.TestLedgers;
import com.thenathe.tally.rules.Specificity;
import com.thenathe.tally.storage.Storage;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.Vec3;

/** What golems make of the ledgers in their chests. */
public class LedgerSortingGameTests {
    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count);
    }

    private static boolean accepts(Yard yard, BlockPos chest, Item item) {
        return yard.index().at(chest).accepts(item);
    }

    private static int ledgersIn(Yard yard, BlockPos chest) {
        int ledgers = 0;
        for (ItemStack stack : yard.open(chest)) {
            ledgers += Ledger.is(stack) ? stack.getCount() : 0;
        }
        return ledgers;
    }

    @GameTest(environment = "tally:ledger_asks", maxTicks = 3000)
    public void aLedgerBringsWhatItListsAndChangesNothingElse(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        BlockPos source = yard.copperChest(3, 0, 3, stack(Items.IRON_INGOT, 20), stack(Items.DIRT, 7), stack(Items.STONE, 9), stack(Items.POTION, 1));
        BlockPos chest = yard.chest(8, 0, 3, stack(Items.STONE, 1), TestLedgers.listing(Items.IRON_INGOT, Items.POTION));
        yard.golem(5, 6);
        helper.startSequence()
                .thenWaitUntil(() -> {
                    helper.assertValueEqual(yard.count(chest, Items.IRON_INGOT), 20, "listed iron, of which there was none");
                    helper.assertValueEqual(yard.count(chest, Items.POTION), 1, "listed potion");
                    helper.assertValueEqual(yard.count(chest, Items.STONE), 10, "stone, not listed but in the chest already");
                })
                .thenIdle(200)
                .thenExecute(() -> {
                    helper.assertValueEqual(yard.count(source, Items.DIRT), 7, "dirt, which nothing asks for");
                    helper.assertValueEqual(ledgersIn(yard, chest), 1, "ledgers in the chest");
                    helper.assertValueEqual(yard.openings.size(), 6, "lids opened");
                })
                .thenSucceed();
    }

    @GameTest(environment = "tally:ledger_first", maxTicks = 2000)
    public void aLedgerComesBeforeAChestThatOnlyHoldsTheItem(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        yard.copperChest(3, 0, 3, stack(Items.IRON_INGOT, 20), stack(Items.GOLD_INGOT, 5));
        BlockPos holding = yard.chest(5, 0, 3, stack(Items.IRON_INGOT, 5), stack(Items.GOLD_INGOT, 1));
        BlockPos listing = yard.chest(11, 0, 11, TestLedgers.listing(Items.IRON_INGOT));
        yard.sign(yard.chest(8, 0, 3), "#c:ingots");
        yard.golem(5, 6);
        helper.succeedWhen(() -> {
            helper.assertValueEqual(yard.count(listing, Items.IRON_INGOT), 20, "iron in the chest with the ledger");
            helper.assertValueEqual(yard.count(holding, Items.GOLD_INGOT), 6, "gold in the chest that holds it");
        });
    }

    @GameTest(environment = "tally:ledger_and_sign", maxTicks = 2000)
    public void aSignAndALedgerAreOneStatement(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        yard.copperChest(3, 0, 3, stack(Items.SPRUCE_LOG, 8), stack(Items.STICK, 8), stack(Items.SPRUCE_WOOD, 8), stack(Items.STONE, 8));
        BlockPos chest = yard.chest(8, 0, 3, stack(Items.STONE, 1), TestLedgers.listing(Items.STICK, Items.SPRUCE_WOOD));
        yard.sign(chest, "Spruce Logs", "-=spruce_wood");
        Storage storage = yard.index().at(chest);
        helper.assertTrue(Specificity.EXACT.equals(storage.match(Items.STICK)), "the list doesn't name the stick");
        helper.assertTrue(storage.match(Items.SPRUCE_LOG) != null, "the sign lost its rule");
        helper.assertTrue(storage.match(Items.SPRUCE_WOOD) == null, "the sign's exclusion doesn't count for the list");
        helper.assertFalse(accepts(yard, chest, Items.STONE), "a chest with a sign takes what it only holds");
        yard.golem(5, 6);
        helper.startSequence()
                .thenWaitUntil(() -> {
                    helper.assertValueEqual(yard.count(chest, Items.SPRUCE_LOG), 8, "logs");
                    helper.assertValueEqual(yard.count(chest, Items.STICK), 8, "sticks");
                })
                .thenIdle(100)
                .thenExecute(() -> helper.assertValueEqual(yard.openings.size(), 4, "lids opened"))
                .thenSucceed();
    }

    @GameTest(environment = "tally:ledgers_add_up")
    public void ledgersAddUpAcrossBothHalvesOfAChest(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        BlockPos left = yard.at(4, 0, 4);
        BlockPos right = yard.at(5, 0, 4);
        yard.chest(5, 0, 4);
        yard.level.setBlockAndUpdate(left, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH).setValue(ChestBlock.TYPE, ChestType.LEFT));
        yard.level.setBlockAndUpdate(right, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH).setValue(ChestBlock.TYPE, ChestType.RIGHT));
        yard.open(left).setItem(0, TestLedgers.listing(Items.DIRT));
        yard.open(left).setItem(1, TestLedgers.listing(Items.SAND));
        yard.open(right).setItem(26, TestLedgers.listing(Items.GRAVEL));
        for (Item item : List.of(Items.DIRT, Items.SAND, Items.GRAVEL)) {
            helper.assertTrue(accepts(yard, left, item), "not accepted: " + item);
        }
        helper.assertFalse(accepts(yard, left, Items.STONE), "stone goes in as if the chest were empty");
        helper.assertFalse(accepts(yard, left, Items.ENCHANTED_BOOK), "a ledger attracts books");
        helper.assertTrue(yard.index().at(left).stacks().isEmpty(), "a ledger counts as something to sort");

        yard.open(right).setItem(26, ItemStack.EMPTY);
        helper.assertFalse(accepts(yard, left, Items.GRAVEL), "a ledger still counts after it was taken out");
        yard.open(left).setItem(0, ItemStack.EMPTY);
        yard.open(left).setItem(1, ItemStack.EMPTY);
        helper.assertTrue(accepts(yard, left, Items.STONE), "the empty chest doesn't take anything any more");
        helper.succeed();
    }

    @GameTest(environment = "tally:ledger_taken_out", maxTicks = 2000)
    public void takingTheLedgerOutStopsAGolemOnItsWay(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        BlockPos source = yard.copperChest(2, 0, 2, stack(Items.IRON_INGOT, 20));
        BlockPos chest = yard.chest(11, 0, 11, stack(Items.STONE, 1), TestLedgers.listing(Items.IRON_INGOT));
        CopperGolem golem = yard.golem(3, 5);
        helper.onEachTick(() -> helper.assertValueEqual(yard.total(Items.IRON_INGOT), 20, "iron in the yard"));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(golem.getMainHandItem().is(Items.IRON_INGOT), "the golem hasn't set out"))
                .thenExecute(() -> yard.open(chest).setItem(1, ItemStack.EMPTY))
                .thenWaitUntil(() -> helper.assertValueEqual(yard.count(source, Items.IRON_INGOT), 20, "iron back in the copper chest"))
                .thenIdle(200)
                .thenExecute(() -> helper.assertValueEqual(yard.count(source, Items.IRON_INGOT), 20, "iron that stays there"))
                .thenSucceed();
    }

    @GameTest(environment = "tally:ledger_never_carried", maxTicks = 2500)
    public void golemsNeverTakeALedger(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        BlockPos source = yard.copperChest(3, 0, 3, TestLedgers.listing(Items.DIRT), stack(Items.ENCHANTED_BOOK, 1), Ledger.blank());
        BlockPos books = yard.chest(8, 0, 3, stack(Items.ENCHANTED_BOOK, 1));
        yard.sign(yard.chest(8, 0, 8), "*");
        CopperGolem golem = yard.golem(5, 6);
        helper.onEachTick(() -> helper.assertFalse(Ledger.is(golem.getMainHandItem()), "the golem carries a ledger"));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(yard.count(books, Items.ENCHANTED_BOOK), 2, "the ordinary book is sorted"))
                .thenIdle(300)
                .thenExecute(() -> {
                    helper.assertValueEqual(ledgersIn(yard, source), 2, "ledgers left in the copper chest");
                    helper.assertValueEqual(yard.openings.size(), 2, "lids opened");
                })
                .thenSucceed();
    }

    @GameTest(environment = "tally:ledger_in_hand", maxTicks = 1500)
    public void aLedgerPutInAGolemsHandGoesToACopperChest(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        BlockPos source = yard.copperChest(3, 0, 3);
        yard.sign(yard.chest(8, 0, 3), "Enchanted Book", "*");
        CopperGolem golem = yard.golem(5, 6);
        golem.setItemInHand(InteractionHand.MAIN_HAND, TestLedgers.listing(Items.DIRT));
        helper.succeedWhen(() -> {
            helper.assertValueEqual(ledgersIn(yard, source), 1, "ledgers in the copper chest");
            helper.assertTrue(golem.getMainHandItem().isEmpty(), "the golem has a second one");
        });
    }

    @GameTest(environment = "tally:ledger_name")
    public void aNameThatStartsWithAHashIsASign(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        BlockPos chest = yard.chest(5, 0, 5, TestLedgers.named("#spruce, -#logs", Items.DIRT), stack(Items.STONE, 1));
        helper.assertTrue(accepts(yard, chest, Items.SPRUCE_PLANKS), "the group in the name doesn't count");
        helper.assertFalse(accepts(yard, chest, Items.SPRUCE_LOG), "the exclusion in the name doesn't count");
        helper.assertTrue(accepts(yard, chest, Items.DIRT), "the list doesn't count");
        helper.assertFalse(accepts(yard, chest, Items.STONE), "the chest takes what it holds, unlike one with a sign");

        yard.open(chest).setItem(0, TestLedgers.named("Stone and Dirt", Items.SAND));
        helper.assertFalse(accepts(yard, chest, Items.DIRT), "a label is a rule");
        helper.assertTrue(accepts(yard, chest, Items.SAND), "the list of a ledger with a label doesn't count");
        yard.open(chest).setItem(0, TestLedgers.named("#blorp", Items.SAND));
        helper.assertTrue(accepts(yard, chest, Items.STONE), "a name nobody understands closed the chest");
        helper.succeed();
    }

    @GameTest(environment = "tally:ledger_barrel")
    public void aLedgerCountsAsARuleForABarrel(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        BlockPos barrel = yard.container(Blocks.BARREL, 5, 0, 5, stack(Items.STONE, 1), TestLedgers.listing(Items.DIRT));
        helper.assertTrue(accepts(yard, barrel, Items.DIRT), "the ledger doesn't count");
        helper.assertFalse(accepts(yard, barrel, Items.STONE), "the barrel takes more than its rule says");
        BlockPos copper = yard.copperChest(9, 0, 5, TestLedgers.listing(Items.DIRT));
        helper.assertFalse(yard.index().at(copper).isDestination(), "a copper chest became a destination");
        helper.succeed();
    }

    @GameTest(environment = "tally:ledger_settings")
    public void theSettingSwitchesLedgersOffAndOnAgain(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        BlockPos chest = yard.chest(5, 0, 5, stack(Items.STONE, 1), TestLedgers.listing(List.of("minecraft:dirt", "gone:thing")));
        BlockPos gone = yard.chest(8, 0, 5, TestLedgers.listing(List.of("gone:thing")));
        BlockPos named = yard.chest(11, 0, 5, stack(Items.STONE, 1), TestLedgers.named("#spruce"));
        BlockPos barrel = yard.container(Blocks.BARREL, 5, 0, 8, TestLedgers.listing(Items.DIRT));
        helper.assertTrue(accepts(yard, chest, Items.DIRT), "the list doesn't count");
        helper.assertTrue(yard.index().at(gone).rule() == null, "a list of nothing known is a rule");
        helper.assertFalse(accepts(yard, gone, Items.DIRT), "a chest with a ledger is an empty one");
        TallyConfig config = TallyConfig.get();
        config.ledgers = false;
        Yard.use(helper, config);
        helper.assertFalse(accepts(yard, chest, Items.DIRT), "the list counts although ledgers are off");
        helper.assertTrue(accepts(yard, chest, Items.STONE), "the chest is no ordinary one");
        helper.assertTrue(yard.index().at(gone).isEmpty() && accepts(yard, gone, Items.DIRT), "a chest with only a ledger isn't an empty one while ledgers are off");
        helper.assertFalse(accepts(yard, named, Items.SPRUCE_PLANKS), "the name counts although ledgers are off");
        helper.assertTrue(accepts(yard, named, Items.STONE), "a name closes the chest although ledgers are off");
        helper.assertFalse(accepts(yard, barrel, Items.DIRT), "a ledger makes a barrel one with a rule although ledgers are off");
        config.ledgers = true;
        config.signRules = false;
        Yard.use(helper, config);
        helper.assertTrue(accepts(yard, chest, Items.DIRT), "the list went away with the signs");
        helper.assertTrue(accepts(yard, named, Items.SPRUCE_PLANKS) && accepts(yard, barrel, Items.DIRT), "ledgers don't count again");
        helper.assertValueEqual(Ledger.read(yard.open(chest).getItem(1)).items(), List.of("minecraft:dirt", "gone:thing"), "list after off and on");
        helper.succeed();
    }

    @GameTest(environment = "tally:ledger_off", maxTicks = 3000)
    public void switchedOffLedgersChangeNothingAndStayWhereTheyAre(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        TallyConfig config = TallyConfig.get();
        config.ledgers = false;
        Yard.use(helper, config);
        BlockPos source = yard.copperChest(3, 0, 3, TestLedgers.listing(Items.DIRT), stack(Items.IRON_INGOT, 20), stack(Items.STONE, 9));
        BlockPos listing = yard.chest(8, 0, 3, TestLedgers.listing(Items.IRON_INGOT));
        BlockPos holding = yard.chest(8, 0, 8, stack(Items.IRON_INGOT, 1));
        CopperGolem golem = yard.golem(5, 6);
        helper.onEachTick(() -> helper.assertFalse(Ledger.is(golem.getMainHandItem()), "the golem carries a ledger"));
        helper.startSequence()
                .thenWaitUntil(() -> {
                    helper.assertValueEqual(yard.count(holding, Items.IRON_INGOT), 21, "iron in the chest that holds it, not in the one that lists it");
                    helper.assertValueEqual(yard.count(listing, Items.STONE), 9, "stone in the chest with only a ledger, as in an empty one");
                })
                .thenIdle(200)
                .thenExecute(() -> {
                    helper.assertValueEqual(ledgersIn(yard, source), 1, "ledgers left in the copper chest");
                    helper.assertValueEqual(ledgersIn(yard, listing), 1, "ledgers left in the chest");
                    helper.assertValueEqual(Ledger.read(yard.open(listing).getItem(0)).items(), List.of("minecraft:iron_ingot"), "list while off");
                    config.ledgers = true;
                    Yard.use(helper, config);
                    helper.assertTrue(accepts(yard, listing, Items.IRON_INGOT), "the list doesn't count again");
                })
                .thenSucceed();
    }

    @GameTest(environment = "tally:ledger_info")
    public void theInfoCommandTellsWhatLedgersAdd(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        BlockPos chest = yard.chest(5, 0, 5, TestLedgers.listing(List.of("minecraft:dirt", "minecraft:sand", "gone:thing")));
        ServerPlayer player = TestPlayers.join(helper, "Reader", Vec3.atBottomCenterOf(yard.at(5, 0, 7)));
        CommandSourceStack operator = player.createCommandSourceStack().withPermission(LevelBasedPermissionSet.GAMEMASTER);
        try {
            player.absSnapTo(player.getX(), player.getY(), player.getZ(), 180, 35);
            player.setYHeadRot(180);
            assertAnswer(helper, yard, operator, player, "Accepts 2 items: Dirt, Sand, and more of what it already holds");
            assertAnswer(helper, yard, operator, player, "1 ledger inside: Dirt, Sand, gone:thing\nListed, but not in this game: gone:thing");
            yard.open(chest).setItem(0, TestLedgers.named("#blorp"));
            assertAnswer(helper, yard, operator, player, "1 ledger inside: nothing listed\nThe name of a ledger isn't understood: #blorp");
            yard.copperChest(5, 0, 5, TestLedgers.listing(Items.DIRT), TestLedgers.listing(Items.SAND));
            assertAnswer(helper, yard, operator, player, "2 ledgers inside: a ledger says nothing in a copper chest, and golems leave it there.");
            helper.succeed();
        } finally {
            TestPlayers.leave(player);
        }
    }

    private static void assertAnswer(GameTestHelper helper, Yard yard, CommandSourceStack operator, ServerPlayer player, String expected) {
        yard.level.getServer().getCommands().performPrefixedCommand(operator, "tally info");
        List<String> answer = TestPlayers.chatLines(player);
        helper.assertTrue(answer.contains(expected), "\"" + expected + "\" isn't in " + answer);
    }
}
