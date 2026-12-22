package com.thenathe.tally.gametest;

import com.thenathe.tally.config.TallyConfig;
import com.thenathe.tally.storage.StackKey;
import com.thenathe.tally.storage.Storage;
import java.util.List;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.Vec3;

/** What happens around a golem while it is on its way, and changes that reach the index by unusual routes. */
public class MishapGameTests {
    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count);
    }

    private static ItemStack named(Item item, int count, String name) {
        ItemStack stack = stack(item, count);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        return stack;
    }

    private static Entity vehicle(Yard yard, EntityType<?> type, int x, int z) {
        Entity vehicle = type.create(yard.level, EntitySpawnReason.COMMAND);
        vehicle.snapTo(Vec3.atBottomCenterOf(yard.at(x, 0, z)));
        yard.level.addFreshEntity(vehicle);
        return vehicle;
    }

    private static void command(Yard yard, String command) {
        yard.level.getServer().getCommands().performPrefixedCommand(yard.level.getServer().createCommandSourceStack().withLevel(yard.level), command);
    }

    private static String coordinates(BlockPos pos) {
        return pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }

    @GameTest(environment = "tally:sign_changed_late", maxTicks = 1500)
    public void obeysASignChangedWhileTheLidIsOpen(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        BlockPos source = yard.copperChest(3, 0, 3, stack(Items.DIRT, 32));
        BlockPos chest = yard.chest(8, 0, 3);
        SignBlockEntity sign = yard.sign(chest, "Dirt");
        yard.golem(5, 6);
        helper.onEachTick(() -> helper.assertValueEqual(yard.total(Items.DIRT), 32, "dirt in the yard"));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(yard.openings, List.of(source, chest), "lids opened"))
                .thenExecute(() -> Yard.write(sign, SignTextSlot.FRONT, "Sand"))
                .thenWaitUntil(() -> helper.assertValueEqual(yard.count(source, Items.DIRT) + yard.count(chest, Items.DIRT), 32, "dirt put away"))
                .thenExecute(() -> helper.assertValueEqual(yard.count(chest, Items.DIRT), 0, "dirt in the sand chest"))
                .thenSucceed();
    }

    @GameTest(environment = "tally:strolling_start", maxTicks = 1500)
    public void walksToTheChestWhenATripStartsDuringAStroll(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        // Both chests can only be used from the block between them, and neither from on top.
        BlockPos source = yard.copperChest(1, 0, 1);
        BlockPos chest = yard.chest(1, 0, 3);
        for (BlockPos blocked : List.of(yard.at(2, 0, 1), yard.at(2, 0, 3), yard.at(1, 0, 4), source.above(), chest.above())) {
            yard.level.setBlockAndUpdate(blocked, Blocks.GLASS.defaultBlockState());
        }
        CopperGolem golem = yard.golem(10, 10);
        Vec3[] loadedAt = new Vec3[1];
        helper.onEachTick(() -> {
            if (golem.getNavigation().isDone() && !golem.getBrain().hasMemoryValue(MemoryModuleType.WALK_TARGET) && yard.openings.isEmpty()) {
                BlockPos next = yard.at(10, 0, golem.blockPosition().getZ() > yard.at(10, 0, 7).getZ() ? 3 : 11);
                golem.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(next, 1.0F, 0));
            }
            if (golem.getMainHandItem().isEmpty()) {
                loadedAt[0] = null;
            } else if (loadedAt[0] == null) {
                loadedAt[0] = golem.position();
                double distance = loadedAt[0].distanceTo(Vec3.atBottomCenterOf(yard.at(1, 0, 2)));
                helper.assertTrue(distance < 1.5, "the golem took items from " + distance + " blocks away");
            }
        });
        helper.runAfterDelay(150, () -> yard.open(source).setItem(0, stack(Items.DIRT, 64)));
        helper.succeedWhen(() -> helper.assertValueEqual(yard.count(chest, Items.DIRT), 64, "dirt sorted"));
    }

    @GameTest(environment = "tally:long_way", maxTicks = 1200)
    public void walksFurtherWithALargerSearchRadius(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        TallyConfig config = TallyConfig.get();
        config.searchRadius = 64;
        Yard.use(helper, config);
        // A winding corridor of some seventy blocks, more than the forty-eight an unmodded golem looks ahead.
        for (int row = 2; row <= 10; row += 2) {
            for (int x = 1; x <= Yard.SIZE; x++) {
                boolean gap = row % 4 == 2 ? x == Yard.SIZE : x == 1;
                for (int y = 0; y < 3 && !gap; y++) {
                    yard.level.setBlockAndUpdate(yard.at(x, y, row), Blocks.BARRIER.defaultBlockState());
                }
            }
        }
        yard.copperChest(1, 0, 1, stack(Items.DIRT, 32));
        BlockPos chest = yard.chest(12, 0, 11);
        yard.golem(3, 1);
        helper.succeedWhen(() -> helper.assertValueEqual(yard.count(chest, Items.DIRT), 32, "dirt at the far end"));
    }

    @GameTest(environment = "tally:riding", maxTicks = 1500)
    public void sortsFromABoatAndWalksOnAfterwards(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        BlockPos source = yard.copperChest(4, 0, 5, stack(Items.DIRT, 32));
        BlockPos beside = yard.chest(6, 0, 5);
        yard.chest(10, 0, 10, stack(Items.SAND, 1));
        CopperGolem golem = yard.golem(5, 6);
        Entity boat = vehicle(yard, EntityTypes.OAK_BOAT, 5, 6);
        golem.startRiding(boat, true, false);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(yard.count(beside, Items.DIRT), 32, "dirt sorted from the boat"))
                .thenExecute(() -> yard.open(source).setItem(0, stack(Items.SAND, 32)))
                .thenExecuteFor(100, () -> helper.assertTrue(golem.getMainHandItem().isEmpty(), "it took sand it can't bring anywhere"))
                .thenExecute(() -> yard.open(source).setItem(0, stack(Items.DIRT, 32)))
                .thenWaitUntil(() -> helper.assertValueEqual(golem.getMainHandItem().getCount(), 32, "dirt in hand"))
                .thenExecute(() -> {
                    golem.stopRiding();
                    boat.discard();
                    golem.snapTo(Vec3.atBottomCenterOf(yard.at(10, 0, 3)));
                })
                .thenIdle(5)
                .thenWaitUntil(() -> helper.assertValueEqual(yard.count(beside, Items.DIRT), 64, "dirt brought on foot"))
                .thenExecute(() -> helper.assertValueEqual(yard.count(source, Items.DIRT), 0, "dirt left"))
                .thenSucceed();
    }

    @GameTest(environment = "tally:cart_moves_on", maxTicks = 1500)
    public void looksAgainAsSoonAsItsVehicleHasMoved(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        BlockPos source = yard.copperChest(9, 0, 9, stack(Items.DIRT, 32));
        yard.chest(11, 0, 9);
        CopperGolem golem = yard.golem(3, 3);
        Entity boat = vehicle(yard, EntityTypes.OAK_BOAT, 3, 3);
        golem.startRiding(boat, true, false);
        helper.startSequence()
                .thenIdle(150)
                .thenWaitUntil(() -> helper.assertTrue(golem.getBrain().hasMemoryValue(MemoryModuleType.TRANSPORT_ITEMS_COOLDOWN_TICKS), "still planning"))
                // Just after one of the plans it makes every ten seconds in any case, it has the longest wait ahead.
                .thenIdle(210)
                .thenExecute(() -> boat.snapTo(Vec3.atBottomCenterOf(yard.at(10, 0, 10))))
                .thenIdle(45)
                .thenExecute(() -> helper.assertTrue(yard.openings.contains(source), "nothing was opened soon after the move"))
                .thenSucceed();
    }

    @GameTest(environment = "tally:components", maxTicks = 3000)
    public void keepsDifferentStacksOfOneItemApart(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        ItemStack damaged = stack(Items.IRON_SWORD, 1);
        damaged.setDamageValue(17);
        ItemStack box = stack(Items.SHULKER_BOX, 1);
        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(stack(Items.DIAMOND, 5))));
        List<ItemStack> stacks = List.of(stack(Items.PAPER, 10), named(Items.PAPER, 10, "Map"), named(Items.PAPER, 7, "Deed"), named(Items.PAPER, 5, "Map"),
                damaged, stack(Items.IRON_SWORD, 1), box, stack(Items.SHULKER_BOX, 1));
        BlockPos source = yard.copperChest(3, 0, 3, stacks.stream().map(ItemStack::copy).toArray(ItemStack[]::new));
        BlockPos chest = yard.chest(8, 0, 3);
        yard.sign(chest, "*");
        yard.golem(5, 5);
        yard.golem(6, 6);
        helper.succeedWhen(() -> {
            helper.assertTrue(yard.open(source).isEmpty(), "something is left");
            Storage sorted = yard.index().at(chest);
            helper.assertValueEqual(sorted.stacks().size(), 7, "kinds of stacks");
            for (ItemStack stack : stacks) {
                int expected = stacks.stream().filter(other -> ItemStack.isSameItemSameComponents(other, stack)).mapToInt(ItemStack::getCount).sum();
                helper.assertValueEqual(sorted.count(StackKey.of(stack)), expected, "of " + stack);
            }
        });
    }

    @GameTest(environment = "tally:filled_meanwhile", maxTicks = 2500)
    public void bringsTheRestBackWhenTheDestinationFillsUp(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        BlockPos source = yard.copperChest(3, 0, 3, stack(Items.DIRT, 64));
        BlockPos chest = yard.chest(9, 0, 9);
        yard.sign(chest, "Dirt", "Cobblestone");
        CopperGolem golem = yard.golem(4, 5);
        helper.onEachTick(() -> helper.assertValueEqual(yard.total(Items.DIRT), 64, "dirt in the yard"));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(yard.openings, List.of(source, chest), "lids opened"))
                .thenExecute(() -> {
                    for (int slot = 0; slot < 27; slot++) {
                        yard.open(chest).setItem(slot, stack(Items.COBBLESTONE, 64));
                    }
                })
                .thenWaitUntil(() -> helper.assertValueEqual(yard.count(source, Items.DIRT), 64, "dirt brought back"))
                .thenExecuteFor(150, () -> helper.assertTrue(golem.getMainHandItem().isEmpty(), "it set out again"))
                .thenSucceed();
    }

    @GameTest(environment = "tally:taken_from_hand", maxTicks = 2500)
    public void carriesOnWhenAPlayerTakesItsLoad(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        yard.copperChest(3, 0, 3, stack(Items.DIRT, 64), stack(Items.SAND, 32));
        BlockPos chest = yard.chest(9, 0, 9);
        yard.sign(chest, "Dirt", "Sand");
        CopperGolem golem = yard.golem(4, 5);
        ServerPlayer player = TestPlayers.join(helper, "Taker", Vec3.atBottomCenterOf(yard.at(11, 0, 2)));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(golem.getMainHandItem().getCount(), 64, "dirt in hand"))
                .thenExecute(() -> {
                    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    golem.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
                    helper.assertTrue(golem.getMainHandItem().isEmpty(), "the golem kept the dirt");
                    TestPlayers.leave(player);
                })
                .thenWaitUntil(() -> helper.assertValueEqual(yard.count(chest, Items.SAND), 32, "sand sorted"))
                .thenExecute(() -> helper.assertValueEqual(yard.total(Items.DIRT), 64, "dirt on the floor"))
                .thenSucceed();
    }

    @GameTest(environment = "tally:switched_midway", maxTicks = 3000)
    public void losesNothingWhenSwitchedOffAndOnMidway(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        yard.copperChest(3, 0, 3, stack(Items.DIRT, 64), stack(Items.DIRT, 64));
        BlockPos chest = yard.chest(9, 0, 9);
        yard.golem(4, 5);
        yard.golem(6, 5);
        helper.onEachTick(() -> {
            helper.assertValueEqual(yard.total(Items.DIRT), 128, "dirt in the yard");
            if (helper.getTick() % 47 == 0) {
                TallyConfig config = TallyConfig.get();
                config.enabled = helper.getTick() > 900 || !config.enabled;
                Yard.use(helper, config);
            }
        });
        helper.succeedWhen(() -> helper.assertValueEqual(yard.count(chest, Items.DIRT), 128, "dirt sorted"));
    }

    @GameTest(environment = "tally:switched_back_on", maxTicks = 1500)
    public void doesNotWaitForItsOwnLidWhenSwitchedBackOn(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        BlockPos source = yard.copperChest(3, 0, 3, stack(Items.DIRT, 64));
        BlockPos chest = yard.chest(9, 0, 9);
        yard.golem(6, 6);
        TallyConfig config = TallyConfig.get();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(yard.index().claims().size(), 1, "trips"))
                .thenExecute(() -> {
                    config.enabled = false;
                    Yard.use(helper, config);
                })
                .thenWaitUntil(() -> helper.assertValueEqual(yard.openings, List.of(source), "lids opened by the unmodded behaviour"))
                .thenExecute(() -> {
                    config.enabled = true;
                    Yard.use(helper, config);
                })
                .thenWaitUntil(() -> helper.assertValueEqual(yard.count(chest, Items.DIRT), 64, "dirt sorted"))
                .thenSucceed();
    }

    @GameTest(environment = "tally:double_split", maxTicks = 2500)
    public void deliversToWhatIsLeftOfADoubleChest(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        yard.copperChest(3, 0, 3, stack(Items.DIRT, 64));
        BlockPos left = yard.chest(9, 0, 9);
        BlockPos right = yard.chest(8, 0, 9);
        yard.level.setBlockAndUpdate(left, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.SOUTH).setValue(ChestBlock.TYPE, ChestType.LEFT));
        yard.level.setBlockAndUpdate(right, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.SOUTH).setValue(ChestBlock.TYPE, ChestType.RIGHT));
        helper.assertValueEqual(yard.index().at(left).blocks().size(), 2, "halves");
        CopperGolem golem = yard.golem(4, 5);
        helper.onEachTick(() -> helper.assertValueEqual(yard.total(Items.DIRT), 64, "dirt in the yard"));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(golem.getMainHandItem().getCount(), 64, "dirt in hand"))
                .thenExecute(() -> yard.level.destroyBlock(yard.index().at(left).pos(), false))
                .thenWaitUntil(() -> helper.assertValueEqual(yard.count(left, Items.DIRT) + yard.count(right, Items.DIRT), 64, "dirt in the other half"))
                .thenSucceed();
    }

    @GameTest(environment = "tally:unusual_changes", maxTicks = 400)
    public void theIndexFollowsCommandsAndHopperMinecarts(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        BlockPos chest = yard.chest(5, 0, 5);
        Supplier<Storage> known = () -> yard.index().at(chest);
        helper.assertTrue(known.get().isEmpty(), "a new chest isn't empty");
        command(yard, "item replace block " + coordinates(chest) + " container.3 with minecraft:dirt 5");
        helper.assertValueEqual(known.get().count(StackKey.of(stack(Items.DIRT, 1))), 5, "dirt after /item");
        command(yard, "setblock " + coordinates(chest) + " minecraft:chest[facing=south]{Items:[{Slot:0b,id:\"minecraft:sand\",count:7}]}");
        helper.assertValueEqual(known.get().count(StackKey.of(stack(Items.SAND, 1))), 7, "sand after /setblock");
        helper.assertFalse(known.get().holds(Items.DIRT), "dirt outlived /setblock");
        command(yard, "data merge block " + coordinates(chest) + " {Items:[]}");
        helper.assertTrue(known.get().isEmpty(), "the chest isn't empty after /data");
        command(yard, "loot insert " + coordinates(chest) + " loot minecraft:blocks/gravel");
        helper.assertFalse(known.get().isEmpty(), "/loot insert went unnoticed");
        command(yard, "setblock " + coordinates(chest) + " minecraft:barrel");
        helper.assertTrue(known.get().isBarrel() && known.get().isEmpty(), "the barrel in the chest's place isn't known");
        command(yard, "setblock " + coordinates(chest) + " minecraft:stone");
        helper.assertTrue(known.get() == null, "the barrel outlived its block");
        command(yard, "setblock " + coordinates(chest) + " minecraft:chest{Items:[{Slot:0b,id:\"minecraft:sand\",count:3}]}");
        BlockPos rail = chest.below();
        command(yard, "setblock " + coordinates(rail) + " minecraft:rail");
        vehicle(yard, EntityTypes.HOPPER_MINECART, 5, 5).snapTo(Vec3.atBottomCenterOf(rail));
        helper.assertValueEqual(known.get().count(StackKey.of(stack(Items.SAND, 1))), 3, "sand before the hopper minecart");
        helper.succeedWhen(() -> helper.assertTrue(known.get().isEmpty(), "what the hopper minecart took went unnoticed"));
    }

    @GameTest(environment = "tally:commands")
    public void theCommandsAnswerOperators(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        BlockPos chest = yard.chest(5, 0, 5, stack(Items.SPRUCE_LOG, 3));
        yard.sign(chest, Direction.NORTH, "Spruce Logs", "blorp");
        yard.golem(9, 9);
        ServerPlayer player = TestPlayers.join(helper, "Operator", Vec3.atBottomCenterOf(yard.at(5, 0, 7)));
        CommandSourceStack source = player.createCommandSourceStack();
        CommandSourceStack operator = source.withPermission(LevelBasedPermissionSet.GAMEMASTER);
        Commands commands = yard.level.getServer().getCommands();
        try {
            player.absSnapTo(player.getX(), player.getY(), player.getZ(), 180, 35);
            player.setYHeadRot(180);
            commands.performPrefixedCommand(source, "tally info");
            helper.assertTrue(TestPlayers.chatLines(player).stream().noneMatch(line -> line.startsWith("Index:")), "a player without permission got an answer");
            commands.performPrefixedCommand(operator, "tally info");
            List<String> answer = TestPlayers.chatLines(player);
            helper.assertTrue(answer.stream().anyMatch(line -> line.startsWith("Index: ")), "no statistics in " + answer);
            helper.assertTrue(answer.contains("Accepts 2 items: Spruce Log, Stripped Spruce Log\nNot understood: \"blorp\""), "no rule in " + answer);
            helper.assertTrue(answer.contains("1 kinds of items inside, 26 empty slots, 1 golem in range."), "no contents in " + answer);

            commands.performPrefixedCommand(operator, "tally reload");
            helper.assertTrue(TestPlayers.chatLines(player).contains("Tally's settings and aliases were read again."), "no answer to a reload");
            helper.assertValueEqual(TallyConfig.get().settleTicks, 40, "the file's settling time after a reload");
            helper.succeed();
        } finally {
            TestPlayers.leave(player);
        }
    }
}
