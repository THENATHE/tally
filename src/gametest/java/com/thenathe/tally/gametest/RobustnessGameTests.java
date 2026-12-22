package com.thenathe.tally.gametest;

import com.thenathe.tally.Tally;
import com.thenathe.tally.config.TallyConfig;
import com.thenathe.tally.storage.Claims;
import com.thenathe.tally.storage.StackKey;
import com.thenathe.tally.storage.Storage;
import com.thenathe.tally.storage.StorageIndex;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.phys.Vec3;

/** Things that must not trouble the server: other threads, failing chests, unloaded chunks, and a lot of everything. */
public class RobustnessGameTests {
    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count);
    }

    @GameTest(environment = "tally:off_thread", maxTicks = 1000)
    public void changesOnOtherThreadsReachTheIndexOnTheServerThread(GameTestHelper helper) {
        List<Thread> threads = new ArrayList<>();
        CompletableFuture.runAsync(() -> Tally.updateIndex(helper.getLevel(), index -> threads.add(Thread.currentThread()))).join();
        helper.assertTrue(threads.isEmpty(), "the index was touched from another thread");
        helper.succeedWhen(() -> helper.assertValueEqual(threads, List.of(helper.getLevel().getServer().getRunningThread()), "threads that touched the index"));
    }

    @GameTest(environment = "tally:sign_reading", maxTicks = 200)
    public void aCrowdOfUnreadSignsIsReadOverSeveralTicks(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        List<SignBlockEntity> signs = new ArrayList<>();
        for (int x = 1; x <= Yard.SIZE; x++) {
            for (int z = 1; z < Yard.SIZE; z += 2) {
                for (int y = 0; y < 3; y++) {
                    SignBlockEntity sign = yard.sign(yard.chest(x, y, z), "Stone", "label " + signs.size());
                    signs.add(sign);
                }
            }
        }
        Predicate<SignBlockEntity> colored = sign -> sign.getUpdateTag(yard.level.registryAccess()).toString().contains(TallyConfig.get().workingColor);
        helper.startSequence()
                .thenIdle(10)
                .thenExecute(() -> {
                    Tally.rulesChanged(yard.level.getServer());
                    long atOnce = signs.stream().filter(colored).count();
                    helper.assertTrue(atOnce > 0 && atOnce <= 64, atOnce + " of " + signs.size() + " signs were read in one go");
                })
                .thenIdle(10)
                .thenExecute(() -> helper.assertValueEqual(signs.stream().filter(colored).count(), (long) signs.size(), "coloured signs soon after"))
                .thenSucceed();
    }

    @GameTest(environment = "tally:fault", maxTicks = 1500)
    public void aFailingChestStopsNeitherTheServerNorTheGolemForGood(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        yard.copperChest(3, 0, 3, stack(Items.DIRT, 64));
        BlockPos chest = yard.chest(8, 0, 3);
        BlockPos failing = yard.chest(10, 0, 10);
        boolean[] asked = new boolean[1];
        yard.level.setBlockEntity(new ChestBlockEntity(failing, yard.level.getBlockState(failing)) {
            @Override
            public ItemStack getItem(int slot) {
                asked[0] = true;
                throw new IllegalStateException("a chest that fails on purpose, for a test");
            }

            @Override
            public List<net.minecraft.world.entity.ContainerUser> getEntitiesWithContainerOpen() {
                return List.of();
            }
        });
        yard.golem(5, 6);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(asked[0], "nobody has looked into the failing chest"))
                .thenIdle(20)
                .thenExecute(() -> yard.level.setBlockEntity(new ChestBlockEntity(failing, yard.level.getBlockState(failing))))
                .thenWaitUntil(() -> helper.assertValueEqual(yard.count(chest, Items.DIRT) + yard.count(failing, Items.DIRT), 64, "dirt sorted"))
                .thenSucceed();
    }

    @GameTest(environment = "tally:unloaded")
    public void lookingForAChestNeverLoadsAChunk(GameTestHelper helper) {
        BlockPos farAway = helper.absolutePos(BlockPos.ZERO).offset(20_000, 0, 20_000);
        helper.assertFalse(helper.getLevel().isLoaded(farAway), "the place is loaded");
        helper.assertTrue(Storage.containerAt(helper.getLevel(), farAway) == null, "a chest was found");
        helper.assertFalse(helper.getLevel().isLoaded(farAway), "the chunk was loaded for it");
        helper.succeed();
    }

    @GameTest(environment = "tally:claims")
    public void claimsAreCountedOnceAndGoAwayWithTheirGolem(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        StorageIndex index = yard.index();
        Claims claims = index.claims();
        BlockPos source = yard.copperChest(3, 0, 3, stack(Items.DIRT, 64), stack(Items.DIRT, 36));
        BlockPos chest = yard.chest(8, 0, 3);
        StackKey dirt = StackKey.of(stack(Items.DIRT, 1));
        UUID first = new UUID(0, 1);
        UUID second = new UUID(0, 2);
        long now = yard.level.getGameTime();
        claims.claim(first, source, dirt, 64, chest, now);
        claims.claim(first, source, dirt, 64, chest, now + 1);
        helper.assertValueEqual(claims.available(index.at(source), dirt, second), 36, "dirt left for the second golem");
        helper.assertValueEqual(claims.available(index.at(source), dirt, first), 100, "dirt for the first golem itself");
        helper.assertValueEqual(claims.room(index.at(chest), dirt, 64, second), 26 * 64, "room for the second golem");
        helper.assertTrue(claims.isComing(index.at(chest), Items.DIRT, second), "the first golem's dirt isn't expected");

        claims.claim(first, null, dirt, 64, chest, now + 2);
        helper.assertValueEqual(claims.available(index.at(source), dirt, second), 100, "dirt once the first golem has its own in hand");
        helper.assertValueEqual(claims.room(index.at(chest), dirt, 64, second), 26 * 64, "room while it is on its way");
        claims.release(first);
        helper.assertValueEqual(claims.room(index.at(chest), dirt, 64, second), 27 * 64, "room after the first golem has gone");
        helper.assertFalse(claims.isAnythingComing(index.at(chest), second), "something is still expected");
        helper.assertValueEqual(claims.size(), 0, "claims");
        helper.succeed();
    }

    @GameTest(environment = "tally:info_reasons")
    public void theInfoCommandSaysWhyAChestIsLeftAlone(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        BlockPos barrel = yard.container(Blocks.BARREL, 5, 0, 5);
        ServerPlayer player = TestPlayers.join(helper, "Operator", Vec3.atBottomCenterOf(yard.at(5, 0, 7)));
        CommandSourceStack operator = player.createCommandSourceStack().withPermission(LevelBasedPermissionSet.GAMEMASTER);
        try {
            player.absSnapTo(player.getX(), player.getY(), player.getZ(), 180, 35);
            player.setYHeadRot(180);
            TallyConfig config = TallyConfig.get();
            config.barrels = TallyConfig.Barrels.NONE;
            config.enabled = false;
            Yard.use(helper, config);
            List<String> answer = info(yard, operator, player);
            helper.assertTrue(answer.stream().anyMatch(line -> line.startsWith("A barrel: golems leave all of them alone")), "no word on barrels in " + answer);
            helper.assertTrue(answer.stream().anyMatch(line -> line.startsWith("Tally is switched off")), "no word on being switched off in " + answer);

            yard.level.getServer().getCommands().performPrefixedCommand(operator.withLevel(yard.level),
                    "data merge block " + barrel.getX() + " " + barrel.getY() + " " + barrel.getZ() + " {LootTable:\"minecraft:chests/simple_dungeon\"}");
            answer = info(yard, operator, player);
            helper.assertTrue(answer.stream().anyMatch(line -> line.startsWith("Golems leave this chest alone")), "no word on the loot in " + answer);
            helper.succeed();
        } finally {
            TestPlayers.leave(player);
        }
    }

    private static List<String> info(Yard yard, CommandSourceStack operator, ServerPlayer player) {
        yard.level.getServer().getCommands().performPrefixedCommand(operator, "tally info");
        return TestPlayers.chatLines(player);
    }

    /** Some thirty golems, a hundred chests, half of them signed, and more coming in all the time. */
    @GameTest(environment = "tally:busy_hall", maxTicks = 2500)
    public void nothingIsLostInABusyHall(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        List<Item> items = BuiltInRegistries.ITEM.stream().filter(item -> item != Items.AIR && item.getDefaultMaxStackSize() == 64).limit(400).toList();
        List<BlockPos> chests = new ArrayList<>();
        for (int x = 1; x <= Yard.SIZE; x += 2) {
            for (int z = 3; z < Yard.SIZE; z += 3) {
                for (int y = 0; y < 4; y++) {
                    BlockPos chest = yard.chest(x, y, z);
                    chests.add(chest);
                    if (chests.size() % 2 == 0) {
                        yard.sign(chest, BuiltInRegistries.ITEM.getKey(items.get(chests.size() * 3)).getPath().replace('_', ' '), chests.size() % 10 == 0 ? "#Dump" : "");
                    }
                }
            }
        }
        List<BlockPos> sources = List.of(yard.copperChest(2, 0, 1), yard.copperChest(6, 0, 1), yard.copperChest(10, 0, 1));
        for (int golem = 0; golem < 30; golem++) {
            yard.golem(1 + golem % Yard.SIZE, 2);
        }
        int[] added = new int[1];
        helper.onEachTick(() -> {
            if (helper.getTick() < 800 && helper.getTick() % 4 == 0) {
                Container source = yard.open(sources.get((int) helper.getTick() / 4 % sources.size()));
                for (int slot = 0; slot < source.getContainerSize(); slot++) {
                    if (source.getItem(slot).isEmpty()) {
                        source.setItem(slot, stack(items.get(added[0] * 7 % items.size()), 1 + added[0] % 64));
                        added[0]++;
                        break;
                    }
                }
            }
            if (helper.getTick() % 20 == 0) {
                int expected = 0;
                for (int index = 0; index < added[0]; index++) {
                    expected += 1 + index % 64;
                }
                helper.assertValueEqual(yard.totalOfAll(), expected, "items in the yard");
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(helper.getTick() > 800, "still filling");
            helper.assertTrue(sources.stream().allMatch(source -> yard.open(source).isEmpty()), "something is left to sort");
        });
    }
}
