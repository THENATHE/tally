package com.thenathe.tally.gametest;

import com.thenathe.tally.config.TallyConfig;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;

/** Real golems, real chests, on a real server. */
public class SortingGameTests {
    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count);
    }

    @GameTest(environment = "tally:full_stack", maxTicks = 1000)
    public void carriesAFullStackInOneTrip(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        BlockPos source = yard.copperChest(3, 0, 3, stack(Items.COBBLESTONE, 20), ItemStack.EMPTY, stack(Items.COBBLESTONE, 44));
        BlockPos chest = yard.chest(8, 0, 3);
        CopperGolem golem = yard.golem(5, 6);
        AtomicInteger largestLoad = new AtomicInteger();
        helper.onEachTick(() -> {
            largestLoad.accumulateAndGet(golem.getMainHandItem().getCount(), Math::max);
            helper.assertValueEqual(yard.total(Items.COBBLESTONE), 64, "cobblestone in the yard");
        });
        helper.succeedWhen(() -> {
            helper.assertValueEqual(yard.count(chest, Items.COBBLESTONE), 64, "cobblestone delivered");
            helper.assertValueEqual(largestLoad.get(), 64, "largest load carried");
            helper.assertValueEqual(yard.openings, List.of(source, chest), "lids opened");
        });
    }

    @GameTest(environment = "tally:spruce_example", maxTicks = 4000)
    public void sortsTheThreeSpruceChests(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        BlockPos source = yard.copperChest(6, 0, 10, stack(Items.SPRUCE_STAIRS, 10), stack(Items.SPRUCE_LOG, 64),
                stack(Items.SPRUCE_PLANKS, 30), stack(Items.STRIPPED_SPRUCE_LOG, 5), stack(Items.SPRUCE_SAPLING, 3), stack(Items.OAK_PLANKS, 7));
        BlockPos everythingElse = yard.chest(3, 0, 2);
        BlockPos planks = yard.chest(6, 0, 2);
        BlockPos logs = yard.chest(9, 0, 2);
        yard.sign(everythingElse, "Spruce");
        yard.sign(planks, "Spruce Planks");
        yard.sign(logs, "Spruce Logs");
        yard.golem(5, 6);
        yard.golem(7, 6);
        helper.succeedWhen(() -> {
            helper.assertValueEqual(yard.count(logs, Items.SPRUCE_LOG), 64, "logs in the log chest");
            helper.assertValueEqual(yard.count(logs, Items.STRIPPED_SPRUCE_LOG), 5, "stripped logs in the log chest");
            helper.assertValueEqual(yard.count(planks, Items.SPRUCE_PLANKS), 30, "planks in the plank chest");
            helper.assertValueEqual(yard.count(everythingElse, Items.SPRUCE_STAIRS), 10, "stairs in the spruce chest");
            helper.assertValueEqual(yard.count(everythingElse, Items.SPRUCE_SAPLING), 3, "saplings in the spruce chest");
            helper.assertValueEqual(yard.count(source, Items.OAK_PLANKS), 7, "oak planks left alone");
            helper.assertValueEqual(yard.openings.size(), 10, "lids opened: one there and one back per kind of item");
        });
    }

    @GameTest(environment = "tally:reach", maxTicks = 4000)
    public void reachesFourChestsHighButNotFive(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        List<Item> items = List.of(Items.DIRT, Items.SAND, Items.GRAVEL, Items.CLAY_BALL, Items.FLINT);
        BlockPos source = yard.copperChest(3, 0, 9);
        for (int height = 0; height < items.size(); height++) {
            Item item = items.get(height);
            yard.open(source).setItem(height, stack(item, 16));
            BlockPos chest = yard.chest(8, height, 2);
            yard.sign(chest, "=" + item.toString());
        }
        yard.golem(5, 6);
        helper.succeedWhen(() -> {
            for (int height = 0; height < 4; height++) {
                helper.assertValueEqual(yard.count(yard.at(8, height, 2), items.get(height)), 16, "items in chest " + (height + 1));
            }
            helper.assertValueEqual(yard.count(source, Items.FLINT), 16, "flint, whose chest is out of reach");
            helper.assertValueEqual(yard.openings.size(), 8, "lids opened");
        });
    }

    @GameTest(environment = "tally:no_destination", maxTicks = 600)
    public void leavesItemsWithoutADestination(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        yard.copperChest(3, 0, 3, stack(Items.DIRT, 64));
        yard.sign(yard.chest(8, 0, 3), "Spruce");
        yard.chest(8, 0, 8, stack(Items.STONE, 1));
        yard.container(Blocks.BARREL, 3, 0, 8);
        CopperGolem golem = yard.golem(5, 6);
        helper.onEachTick(() -> {
            helper.assertTrue(golem.getMainHandItem().isEmpty(), "the golem took dirt that has nowhere to go");
            helper.assertTrue(yard.openings.isEmpty(), "a chest was opened for nothing");
        });
        helper.runAfterDelay(550, helper::succeed);
    }

    @GameTest(environment = "tally:quiet_idle", maxTicks = 3000)
    public void opensNothingWhileIdleAndNoticesAHopper(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        BlockPos source = yard.copperChest(3, 0, 3, stack(Items.DIRT, 10));
        BlockPos chest = yard.chest(8, 0, 3, stack(Items.DIRT, 1));
        yard.golem(5, 6);
        yard.golem(6, 6);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(yard.count(chest, Items.DIRT), 11, "dirt sorted"))
                .thenIdle(40)
                .thenExecute(yard.openings::clear)
                .thenExecuteFor(1200, () -> helper.assertTrue(yard.openings.isEmpty(), "a chest was opened while there was nothing to do"))
                .thenExecute(() -> {
                    BlockPos hopper = source.above();
                    yard.level.setBlockAndUpdate(hopper, Blocks.HOPPER.defaultBlockState());
                    yard.open(hopper).setItem(0, stack(Items.DIRT, 5));
                })
                .thenWaitUntil(() -> {
                    helper.assertValueEqual(yard.count(chest, Items.DIRT), 16, "dirt from the hopper sorted");
                    helper.assertTrue(yard.openings.size() <= 6, "too many openings for five items: " + yard.openings.size());
                })
                .thenSucceed();
    }

    @GameTest(environment = "tally:destination_broken", maxTicks = 2500)
    public void losesNothingWhenTheDestinationBreaks(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        BlockPos source = yard.copperChest(3, 0, 3, stack(Items.DIAMOND, 64));
        BlockPos first = yard.chest(10, 0, 3);
        yard.sign(first, "Diamond");
        BlockPos second = yard.chest(10, 0, 9);
        yard.sign(second, "Gems", "Diamonds -block");
        yard.sign(second, Direction.WEST, "*");
        CopperGolem golem = yard.golem(4, 6);
        helper.onEachTick(() -> helper.assertValueEqual(yard.total(Items.DIAMOND), 64, "diamonds in the yard"));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(golem.getMainHandItem().getCount(), 64, "diamonds in hand"))
                .thenExecute(() -> yard.level.destroyBlock(first, false))
                .thenWaitUntil(() -> helper.assertValueEqual(yard.count(second, Items.DIAMOND), 64, "diamonds in the second chest"))
                .thenExecute(() -> {
                    yard.open(second).clearContent();
                    yard.open(second).setChanged();
                    yard.open(source).setItem(0, stack(Items.DIAMOND, 64));
                })
                .thenWaitUntil(() -> helper.assertValueEqual(golem.getMainHandItem().getCount(), 64, "diamonds in hand again"))
                .thenExecute(() -> yard.level.destroyBlock(second, false))
                .thenWaitUntil(() -> helper.assertValueEqual(yard.count(source, Items.DIAMOND), 64, "diamonds brought back"))
                .thenExecuteFor(100, () -> helper.assertTrue(golem.getMainHandItem().isEmpty(), "the golem took them out again"))
                .thenSucceed();
    }

    @GameTest(environment = "tally:golem_killed", maxTicks = 1000)
    public void dropsTheWholeStackWhenKilledAndKeepsItWhenSaved(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        yard.copperChest(3, 0, 3, stack(Items.EMERALD, 64));
        yard.chest(10, 0, 9);
        CopperGolem golem = yard.golem(4, 6);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(golem.getMainHandItem().getCount(), 64, "emeralds in hand"))
                .thenExecute(() -> {
                    TagValueOutput saved = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, yard.level.registryAccess());
                    golem.saveWithoutId(saved);
                    CopperGolem loaded = EntityTypes.COPPER_GOLEM.create(yard.level, EntitySpawnReason.LOAD);
                    loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, yard.level.registryAccess(), saved.buildResult()));
                    helper.assertValueEqual(loaded.getMainHandItem().getCount(), 64, "emeralds after saving and loading");
                    golem.kill(yard.level);
                })
                .thenIdle(30)
                .thenExecute(() -> helper.assertValueEqual(yard.total(Items.EMERALD), 64, "emeralds after the golem died"))
                .thenSucceed();
    }

    @GameTest(environment = "tally:two_golems", maxTicks = 2000)
    public void twoGolemsShareTheWork(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        BlockPos source = yard.copperChest(3, 0, 3, stack(Items.COBBLESTONE, 64));
        BlockPos chest = yard.chest(9, 0, 9);
        List<CopperGolem> golems = List.of(yard.golem(5, 5), yard.golem(6, 5));
        helper.onEachTick(() -> {
            long carrying = golems.stream().filter(golem -> !golem.getMainHandItem().isEmpty()).count();
            helper.assertTrue(carrying <= 1, "both golems carry from one stack");
            helper.assertTrue(yard.index().claims().size() <= 1, "both golems claimed the same stack");
        });
        helper.succeedWhen(() -> {
            helper.assertValueEqual(yard.count(chest, Items.COBBLESTONE), 64, "cobblestone delivered");
            helper.assertValueEqual(yard.openings, List.of(source, chest), "lids opened");
        });
    }

    @GameTest(environment = "tally:last_slot", maxTicks = 2500)
    public void twoGolemsDoNotFightOverTheLastRoom(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        BlockPos source = yard.copperChest(3, 0, 3, stack(Items.SPRUCE_LOG, 64), stack(Items.SPRUCE_LOG, 64));
        BlockPos logs = yard.chest(9, 0, 3);
        for (int slot = 0; slot < 26; slot++) {
            yard.open(logs).setItem(slot, stack(Items.SPRUCE_LOG, 64));
        }
        yard.open(logs).setItem(26, stack(Items.SPRUCE_LOG, 54));
        yard.sign(logs, "Spruce logs");
        BlockPos overflow = yard.chest(9, 0, 9);
        yard.sign(overflow, "*");
        yard.golem(5, 5);
        yard.golem(6, 5);
        int total = yard.total(Items.SPRUCE_LOG);
        helper.onEachTick(() -> helper.assertValueEqual(yard.total(Items.SPRUCE_LOG), total, "logs in the yard"));
        helper.succeedWhen(() -> {
            helper.assertValueEqual(yard.count(logs, Items.SPRUCE_LOG), 27 * 64, "logs in the full chest");
            helper.assertValueEqual(yard.count(overflow, Items.SPRUCE_LOG), 118, "logs that fell through");
            helper.assertValueEqual(yard.count(source, Items.SPRUCE_LOG), 0, "logs left");
        });
    }

    @GameTest(environment = "tally:off_limits", maxTicks = 600)
    public void leavesLockedAndUnopenedLootChestsAlone(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        yard.copperChest(3, 0, 3, stack(Items.DIRT, 64));
        BlockPos loot = yard.chest(8, 0, 3);
        ((ChestBlockEntity) yard.level.getBlockEntity(loot)).setLootTable(BuiltInLootTables.SIMPLE_DUNGEON, 1L);
        yard.level.getBlockEntity(loot).setChanged();
        BlockPos blocked = yard.chest(8, 0, 8);
        yard.level.setBlockAndUpdate(blocked.above(), Blocks.STONE.defaultBlockState());
        yard.golem(5, 6);
        helper.runAfterDelay(400, () -> {
            helper.assertTrue(yard.openings.isEmpty(), "a chest was opened");
            helper.assertTrue(((ChestBlockEntity) yard.level.getBlockEntity(loot)).getLootTable() != null, "the loot was rolled");
            helper.assertTrue(yard.index().at(loot) == null, "the loot chest is in use");
            yard.level.removeBlock(blocked.above(), false);
        });
        helper.runAfterDelay(401, () -> helper.succeedWhen(() ->
                helper.assertTrue(!yard.openings.isEmpty(), "the unblocked chest is never used")));
    }

    @GameTest(environment = "tally:barrels", maxTicks = 1500)
    public void usesBarrelsWithARuleSign(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        yard.copperChest(3, 0, 3, stack(Items.BREAD, 12), stack(Items.APPLE, 12));
        BlockPos signed = yard.container(Blocks.BARREL, 8, 0, 3);
        yard.sign(signed, "Food", "-apple");
        BlockPos plain = yard.container(Blocks.BARREL, 8, 0, 8, stack(Items.APPLE, 1));
        yard.golem(5, 6);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(yard.count(signed, Items.BREAD), 12, "bread in the signed barrel"))
                .thenIdle(200)
                .thenExecute(() -> helper.assertValueEqual(yard.count(plain, Items.APPLE), 1, "apples in the plain barrel"))
                .thenSucceed();
    }

    @GameTest(environment = "tally:switched_off", maxTicks = 1500)
    public void behavesAsVanillaWhenSwitchedOff(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        TallyConfig config = TallyConfig.get();
        config.enabled = false;
        Yard.use(helper, config);
        yard.copperChest(3, 0, 3, stack(Items.COBBLESTONE, 64));
        BlockPos chest = yard.chest(8, 0, 3);
        yard.golem(5, 6);
        helper.succeedWhen(() -> helper.assertValueEqual(yard.count(chest, Items.COBBLESTONE), 16, "vanilla's sixteen at a time"));
    }

    @GameTest(environment = "tally:dump_holder", maxTicks = 1500)
    public void aChestThatHasTheItemComesBeforeTheDump(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        yard.copperChest(3, 0, 3, stack(Items.DIRT, 64));
        yard.sign(yard.chest(5, 0, 3, stack(Items.DIRT, 1)), "#Dump");
        BlockPos holder = yard.chest(9, 0, 9, stack(Items.DIRT, 1));
        yard.golem(5, 6);
        helper.succeedWhen(() -> helper.assertValueEqual(yard.count(holder, Items.DIRT), 65, "dirt in the chest that had some"));
    }

    @GameTest(environment = "tally:dump_unasked", maxTicks = 1500)
    public void whatNoChestHasOrAsksForGoesToTheDump(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        yard.copperChest(3, 0, 3, stack(Items.DIRT, 64));
        yard.chest(5, 0, 3);
        yard.sign(yard.chest(7, 0, 3), "*");
        yard.sign(yard.chest(11, 0, 3), "Spruce");
        BlockPos dump = yard.container(Blocks.BARREL, 9, 0, 9);
        yard.sign(dump, "#Dump");
        yard.golem(5, 6);
        helper.succeedWhen(() -> helper.assertValueEqual(yard.count(dump, Items.DIRT), 64, "dirt in the dump"));
    }

    @GameTest(environment = "tally:dump_asked", maxTicks = 1500)
    public void whatASignAsksForIgnoresTheDump(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        yard.copperChest(3, 0, 3, stack(Items.SPRUCE_STAIRS, 64));
        yard.sign(yard.chest(5, 0, 3, stack(Items.SPRUCE_STAIRS, 1)), "#dump");
        BlockPos spruce = yard.chest(9, 0, 9);
        yard.sign(spruce, "Spruce");
        yard.golem(5, 6);
        helper.succeedWhen(() -> helper.assertValueEqual(yard.count(spruce, Items.SPRUCE_STAIRS), 64, "stairs in the spruce chest"));
    }

    @GameTest(environment = "tally:dump_full", maxTicks = 1500)
    public void aFullDumpPassesItemsOn(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        yard.copperChest(3, 0, 3, stack(Items.DIRT, 64));
        BlockPos dump = yard.chest(5, 0, 3);
        for (int slot = 0; slot < 27; slot++) {
            yard.open(dump).setItem(slot, stack(Items.DIRT, slot == 0 ? 44 : 64));
        }
        yard.sign(dump, "#Dump");
        yard.chest(7, 0, 3);
        BlockPos catchAll = yard.chest(9, 0, 9);
        yard.sign(catchAll, "*");
        yard.golem(5, 6);
        helper.succeedWhen(() -> {
            helper.assertValueEqual(yard.count(dump, Items.DIRT), 27 * 64, "dirt in the dump");
            helper.assertValueEqual(yard.count(catchAll, Items.DIRT), 44, "dirt in the catch-all chest");
        });
    }

    @GameTest(environment = "tally:dump_exclusion", maxTicks = 1500)
    public void aDumpKeepsToItsExclusions(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        BlockPos source = yard.copperChest(3, 0, 3, stack(Items.OAK_LEAVES, 64), stack(Items.DIRT, 64), stack(Items.SAND, 64));
        BlockPos dump = yard.chest(5, 0, 3);
        yard.sign(dump, "#Dump", "-leaves", "Sand");
        yard.golem(5, 6);
        helper.startSequence()
                .thenWaitUntil(() -> {
                    helper.assertValueEqual(yard.count(dump, Items.DIRT), 64, "dirt in the dump");
                    helper.assertValueEqual(yard.count(dump, Items.SAND), 64, "sand in the dump, which also asks for it");
                })
                .thenExecuteFor(100, () -> helper.assertValueEqual(yard.count(source, Items.OAK_LEAVES), 64, "leaves left alone"))
                .thenSucceed();
    }
}
