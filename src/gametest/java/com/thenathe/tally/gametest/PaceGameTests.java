package com.thenathe.tally.gametest;

import com.thenathe.tally.config.TallyConfig;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.entity.animal.golem.CopperGolemState;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;

/** How long golems stay at a chest and how fast they walk. */
public class PaceGameTests {
    /** Sorts one stack and checks for how many ticks each of the two lids was open. */
    private static void checkVisits(GameTestHelper helper, int configured, int expected) {
        Yard yard = Yard.open(helper);
        TallyConfig config = TallyConfig.get();
        config.interactionTicks = configured;
        Yard.use(helper, config);
        BlockPos source = yard.copperChest(3, 0, 3, new ItemStack(Items.DIRT, 64));
        BlockPos chest = yard.chest(8, 0, 3);
        CopperGolem golem = yard.golem(5, 6);
        List<BlockPos> openTicks = new ArrayList<>();
        helper.onEachTick(() -> {
            for (BlockPos pos : List.of(source, chest)) {
                if (!yard.open(pos).getEntitiesWithContainerOpen().isEmpty()) {
                    openTicks.add(pos);
                    helper.assertValueEqual(yard.count(pos, Items.DIRT), pos.equals(source) ? 64 : 0, "dirt in the chest before its lid closes");
                }
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(yard.count(chest, Items.DIRT), 64, "dirt sorted"))
                .thenIdle(10)
                .thenExecute(() -> {
                    // Opened in the first tick of the visit and closed in the last.
                    helper.assertValueEqual(openTicks.stream().filter(source::equals).count(), expected - 1L, "ticks the copper chest was open");
                    helper.assertValueEqual(openTicks.stream().filter(chest::equals).count(), expected - 1L, "ticks the chest was open");
                    helper.assertValueEqual(golem.getState(), CopperGolemState.IDLE, "the golem's pose afterwards");
                })
                .thenSucceed();
    }

    @GameTest(environment = "tally:visit_default", maxTicks = 1000)
    public void aVisitTakesOneSecond(GameTestHelper helper) {
        checkVisits(helper, new TallyConfig().interactionTicks, 20);
    }

    @GameTest(environment = "tally:visit_vanilla", maxTicks = 1000)
    public void aVisitCanTakeAsLongAsInVanilla(GameTestHelper helper) {
        checkVisits(helper, 60, 60);
    }

    @GameTest(environment = "tally:visit_shortest", maxTicks = 1000)
    public void theShortestVisitStillWorks(GameTestHelper helper) {
        checkVisits(helper, 1, 10);
    }

    @GameTest(environment = "tally:speed", maxTicks = 1000)
    public void golemsWalkTwiceAsFastUntilToldOtherwise(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        CopperGolem golem = yard.golem(1, 6);
        double vanilla = golem.getAttributeBaseValue(Attributes.MOVEMENT_SPEED);
        helper.assertTrue(golem.getAttributeValue(Attributes.MOVEMENT_SPEED) > vanilla, "a new golem isn't faster");
        TagValueOutput saved = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, yard.level.registryAccess());
        golem.saveWithoutId(saved);
        helper.assertFalse(saved.buildResult().toString().contains("tally"), "the speed is saved with the golem");

        List<Double> steps = new ArrayList<>();
        Vec3[] before = {golem.position()};
        helper.onEachTick(() -> {
            double step = golem.position().distanceTo(before[0]);
            if (step > 0) {
                steps.add(step);
            }
            before[0] = golem.position();
        });
        double[] fastPace = new double[1];
        helper.startSequence()
                .thenWaitUntil(() -> walkTo(helper, golem, yard.at(12, 0, 6)))
                .thenExecute(() -> {
                    fastPace[0] = usual(steps);
                    TallyConfig config = TallyConfig.get();
                    config.speedMultiplier = 1.0;
                    Yard.use(helper, config);
                    helper.assertValueEqual(golem.getAttributeValue(Attributes.MOVEMENT_SPEED), vanilla, "speed at 1.0");
                })
                .thenIdle(10)
                .thenExecute(steps::clear)
                .thenWaitUntil(() -> walkTo(helper, golem, yard.at(1, 0, 6)))
                .thenExecute(() -> {
                    double ratio = fastPace[0] / usual(steps);
                    helper.assertTrue(ratio > 1.9 && ratio < 2.1, "the golem walks " + ratio + " times as fast as in vanilla");
                    TallyConfig config = TallyConfig.get();
                    config.speedMultiplier = 2.0;
                    config.enabled = false;
                    Yard.use(helper, config);
                    helper.assertValueEqual(golem.getAttributeValue(Attributes.MOVEMENT_SPEED), vanilla, "speed while switched off");
                })
                .thenSucceed();
    }

    /** The median, which setting off, turning and stopping don't change. */
    private static double usual(List<Double> steps) {
        return steps.stream().sorted().toList().get(steps.size() / 2);
    }

    /** Asks for the target again each tick, as idle strolling may put its own in between. */
    private static void walkTo(GameTestHelper helper, CopperGolem golem, BlockPos to) {
        golem.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(to, 1.0F, 0));
        helper.assertTrue(golem.blockPosition().closerThan(to, 1.5), "the golem isn't there yet");
    }

    /** The copper chest is behind a closed door, the other chest up a flight of stairs. */
    private static void checkDoorAndStairs(GameTestHelper helper, double speed) {
        Yard yard = Yard.open(helper);
        TallyConfig config = TallyConfig.get();
        config.speedMultiplier = speed;
        Yard.use(helper, config);
        BlockPos source = yard.copperChest(3, 0, 1, new ItemStack(Items.DIRT, 64), new ItemStack(Items.SAND, 64));
        for (int x = 1; x <= Yard.SIZE; x++) {
            for (int y = 0; y < 3; y++) {
                yard.level.setBlockAndUpdate(yard.at(x, y, 4), Blocks.STONE.defaultBlockState());
            }
        }
        BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH);
        yard.level.setBlock(yard.at(6, 0, 4), door, 2 | 16);
        yard.level.setBlock(yard.at(6, 1, 4), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 2 | 16);
        for (int step = 0; step < 3; step++) {
            for (int below = 0; below < step; below++) {
                yard.level.setBlockAndUpdate(yard.at(6 + step, below, 9), Blocks.STONE.defaultBlockState());
            }
            yard.level.setBlockAndUpdate(yard.at(6 + step, step, 9), Blocks.STONE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST));
        }
        for (int x = 9; x <= Yard.SIZE; x++) {
            yard.level.setBlockAndUpdate(yard.at(x, 2, 9), Blocks.STONE.defaultBlockState());
        }
        BlockPos chest = yard.chest(12, 3, 9);
        yard.sign(chest, Direction.NORTH, "Dirt", "Sand");
        TallyConfig.get().reachHeight = 1;
        yard.golem(5, 2);
        helper.succeedWhen(() -> {
            helper.assertValueEqual(yard.count(chest, Items.DIRT) + yard.count(chest, Items.SAND), 128, "items upstairs");
            helper.assertValueEqual(yard.openings, List.of(source, chest, source, chest), "lids opened");
        });
    }

    @GameTest(environment = "tally:door_and_stairs", maxTicks = 1500)
    public void doorsAndStairsWorkAtDoubleSpeed(GameTestHelper helper) {
        checkDoorAndStairs(helper, 2.0);
    }

    @GameTest(environment = "tally:door_and_stairs_fastest", maxTicks = 1500)
    public void doorsAndStairsWorkAtTheHighestSpeed(GameTestHelper helper) {
        checkDoorAndStairs(helper, 4.0);
    }

    @GameTest(environment = "tally:door_and_stairs_slowest", maxTicks = 3000)
    public void doorsAndStairsWorkAtTheLowestSpeed(GameTestHelper helper) {
        checkDoorAndStairs(helper, 0.5);
    }
}
