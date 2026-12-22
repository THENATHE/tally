package com.thenathe.tally.golem;

import com.thenathe.tally.Faults;
import com.thenathe.tally.Tally;
import com.thenathe.tally.config.TallyConfig;
import com.thenathe.tally.storage.StackKey;
import com.thenathe.tally.storage.Storage;
import com.thenathe.tally.storage.StorageIndex;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.behavior.BehaviorUtils;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.behavior.TransportItemsBetweenContainers;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.entity.animal.golem.CopperGolemState;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;

/**
 * Sorting from the shared index, in the place of vanilla's behaviour of trying one chest after another. Extending the
 * vanilla class keeps its memories and entry conditions, and lets the {@code enabled} setting hand the golem back to
 * vanilla at any time.
 *
 * <p>The golem always knows both ends of a trip before it takes the first step: what it fetches, and a chest with
 * room for it. Items change place only in {@link #takeItems} and {@link #putItems}, each within a single tick; at
 * every other moment they are in a chest or in the golem's hand, both of which the game saves and drops as usual.
 */
public final class SortingBehavior extends TransportItemsBetweenContainers {
    private static final float SPEED = 1.0F;
    private static final int OPEN_TICK = 1;
    private static final int SOUND_TICK = 9;
    /**
     * Clients play a fixed three-second animation at a chest. For its first fifteen ticks the golem just reaches in;
     * then it twists sideways to rummage. A visit too short for that ends the animation before the twist, so the
     * golem doesn't snap out of it when it leaves.
     */
    private static final int REACHING_TICKS = 15;
    private static final int SHORT_VISIT_TICKS = 30;
    private static final double QUEUING_DISTANCE = 3.0;

    private static final int IDLE_CHECK_TICKS = 20;
    /** After running into the budget for reading chests and signs, which starts afresh every tick. */
    private static final int NEXT_READING_TICKS = 2;
    private static final int TICKS_AFTER_FAULT = 200;
    /** Replans at least this often, for what the index can't see: an unblocked lid, a new path, a cat that got up. */
    private static final int FORCED_PLAN_TICKS = 200;
    private static final int UNREACHABLE_TICKS = 1200;
    private static final int PATHS_PER_PLAN = 3;
    private static final int REVALIDATE_TICKS = 20;
    private static final int BASE_TRAVEL_TICKS = 200;
    private static final int TRAVEL_TICKS_PER_BLOCK = 25;
    /** An idle golem further than this from its copper chest walks back instead of drifting out of range. */
    private static final int HOME_DISTANCE = 6;
    /** How far ahead a golem looks for a way, in vanilla and per block of search radius when that needs more. */
    private static final float VANILLA_PATH_LENGTH = 48.0F;
    private static final float PATH_LENGTH_PER_BLOCK = 1.5F;

    private enum Phase {
        TRAVELLING,
        INTERACTING
    }

    private static boolean installed;

    private Haul haul;
    private Phase phase = Phase.TRAVELLING;
    private List<BlockPos> stopBlocks = List.of();
    private BlockPos standing;
    private int travelTicksLeft;
    private int interactionTicks;
    private long plannedRevision;
    private long nextForcedPlan;
    private BlockPos plannedAt;
    private boolean planAgainSoon;
    private boolean ranOutOfReading;
    private final Map<BlockPos, Long> unreachableUntil = new HashMap<>();

    public SortingBehavior(
            float speedModifier,
            Predicate<BlockState> sourceBlocks,
            Predicate<BlockState> destinationBlocks,
            int horizontalSearchDistance,
            int verticalSearchDistance,
            Map<ContainerInteractionState, OnTargetReachedInteraction> interactions,
            Consumer<PathfinderMob> onStartTravelling,
            Predicate<TransportItemTarget> shouldQueue) {
        super(speedModifier, sourceBlocks, destinationBlocks, horizontalSearchDistance, verticalSearchDistance,
                interactions, onStartTravelling, shouldQueue);
        installed = true;
    }

    /** False after a golem has loaded if another mod gives golems a behaviour of its own in the place of vanilla's. */
    public static boolean isInstalled() {
        return installed;
    }

    // ---- when to work ----------------------------------------------------------------------------------------

    @Override
    protected boolean checkExtraStartConditions(ServerLevel level, PathfinderMob golem) {
        if (!TallyConfig.get().enabled) {
            return super.checkExtraStartConditions(level, golem);
        }
        try {
            return hasSomethingToDo(level, golem);
        } catch (RuntimeException fault) {
            giveUp(level, golem, fault);
            return false;
        }
    }

    private boolean hasSomethingToDo(ServerLevel level, PathfinderMob golem) {
        if (golem.isLeashed() || !canWalkOrRide(golem)) {
            return false;
        }
        StorageIndex index = Tally.index(level);
        if (!isWorthPlanning(index, golem)) {
            rest(golem);
            return false;
        }
        haul = plan(index, golem);
        if (haul == null) {
            if (ranOutOfReading) {
                rest(golem, NEXT_READING_TICKS);
            } else {
                rest(golem);
            }
            return false;
        }
        return true;
    }

    /** Leaves the golem idle for a while after an exception. What it carries stays in its hand for the next plan. */
    private void giveUp(ServerLevel level, PathfinderMob golem, RuntimeException fault) {
        Faults.report("planning for or moving the copper golem at " + golem.blockPosition().toShortString(), fault);
        Tally.index(level).claims().release(golem.getUUID());
        haul = null;
        planAgainSoon = true;
        endInteraction(golem);
        rest(golem, TICKS_AFTER_FAULT);
    }

    private static boolean canWalkOrRide(PathfinderMob golem) {
        return golem.onGround() || golem.isInLiquid() || golem.isPassenger();
    }

    private boolean isWorthPlanning(StorageIndex index, PathfinderMob golem) {
        boolean vehicleMoved = golem.isPassenger() && !golem.blockPosition().equals(plannedAt);
        return planAgainSoon || vehicleMoved
                || golem.level().getGameTime() >= nextForcedPlan
                || index.revision() != plannedRevision
                && index.revisionNear(golem.blockPosition(), TallyConfig.get().searchRadius) > plannedRevision;
    }

    private static void rest(PathfinderMob golem) {
        rest(golem, IDLE_CHECK_TICKS + golem.getRandom().nextInt(IDLE_CHECK_TICKS / 2));
    }

    /** The cooldown memory is what lets vanilla's idle strolling run. */
    private static void rest(PathfinderMob golem, int ticks) {
        golem.getBrain().setMemory(MemoryModuleType.TRANSPORT_ITEMS_COOLDOWN_TICKS, ticks);
    }

    @Override
    protected void start(ServerLevel level, PathfinderMob golem, long timestamp) {
        super.start(level, golem, timestamp);
        if (haul != null) {
            setOut(golem);
        }
    }

    @Override
    protected boolean canStillUse(ServerLevel level, PathfinderMob golem, long timestamp) {
        if (!TallyConfig.get().enabled) {
            // A trip still under way ends here. Left over, it would be taken up again after vanilla had opened chests.
            return haul == null && super.canStillUse(level, golem, timestamp);
        }
        return haul != null && !golem.isPanicking() && !golem.isLeashed();
    }

    @Override
    protected void stop(ServerLevel level, PathfinderMob golem, long timestamp) {
        if (haul != null) {
            abandon(Tally.index(level), golem);
        }
        super.stop(level, golem, timestamp);
    }

    /** Gives the claimed items and room back to the other golems. */
    private void abandon(StorageIndex index, PathfinderMob golem) {
        index.claims().release(golem.getUUID());
        index.storageChanged(haul.nextStop());
        haul = null;
        planAgainSoon = true;
        endInteraction(golem);
        stopWalking(golem);
    }

    // ---- planning --------------------------------------------------------------------------------------------

    /** Picks the next trip, makes sure the golem can walk it, and claims it; null if there is nothing to do. */
    private Haul plan(StorageIndex index, PathfinderMob golem) {
        long now = golem.level().getGameTime();
        long revision = index.revision();
        planAgainSoon = false;
        plannedAt = golem.blockPosition();
        golem.getNavigation().setRequiredPathLength(Math.max(VANILLA_PATH_LENGTH, TallyConfig.get().searchRadius * PATH_LENGTH_PER_BLOCK));
        unreachableUntil.values().removeIf(until -> until <= now);

        List<Storage> storages = storagesNear(index, golem);
        ranOutOfReading = storages == null;
        if (ranOutOfReading) {
            planAgainSoon = true;
            return null;
        }
        for (int attempt = 0; attempt < PATHS_PER_PLAN; attempt++) {
            HaulPlanner planner = new HaulPlanner(golem, index, storages, storage -> !unreachableUntil.containsKey(storage.pos()));
            ItemStack held = golem.getMainHandItem();
            Haul next = held.isEmpty() ? planner.planPickup() : planner.planDelivery(held);
            if (next == null) {
                plannedRevision = revision;
                nextForcedPlan = now + FORCED_PLAN_TICKS;
                planAgainSoon = planner.isWaitingForMore();
                returnHome(golem, storages);
                return null;
            }
            if (findWay(index, golem, next)) {
                claim(index, golem, next);
                return next;
            }
        }
        planAgainSoon = true;
        return null;
    }

    private static List<Storage> storagesNear(StorageIndex index, PathfinderMob golem) {
        TallyConfig config = TallyConfig.get();
        if (!golem.isPassenger()) {
            return index.near(golem.blockPosition(), config.searchRadius, config.verticalSearchRadius);
        }
        List<Storage> near = index.near(golem.blockPosition(), 2, config.reachHeight);
        return near == null ? null : near.stream().filter(storage -> Reach.isBesideRider(golem, storage.blocks())).toList();
    }

    /**
     * Checks the way to the next stop and, for a pickup, to the destination too, so that nothing is taken that can't
     * be delivered. Chests that can't be reached are left out of this golem's plans for a while.
     */
    private boolean findWay(StorageIndex index, PathfinderMob golem, Haul next) {
        Storage stop = index.at(next.nextStop());
        if (stop == null) {
            return false;
        }
        if (golem.isPassenger()) {
            standing = golem.blockPosition();
            stopBlocks = stop.blocks();
            travelTicksLeft = BASE_TRAVEL_TICKS;
            return true;
        }
        if (next.isPickup() && wayTo(golem, index.at(next.destination())) == null) {
            return false;
        }
        Path way = wayTo(golem, stop);
        if (way == null) {
            return false;
        }
        standing = way.getTarget();
        stopBlocks = stop.blocks();
        travelTicksLeft = BASE_TRAVEL_TICKS + way.getNodeCount() * TRAVEL_TICKS_PER_BLOCK;
        return true;
    }

    private Path wayTo(PathfinderMob golem, Storage storage) {
        if (storage == null) {
            return null;
        }
        // While it follows a path, createPath may hand that one back although it leads elsewhere.
        golem.getNavigation().stop();
        Set<BlockPos> targets = Reach.standingBlocks(golem.level(), storage.blocks());
        Path path = targets.isEmpty() ? null : golem.getNavigation().createPath(targets, 0);
        if (path != null && path.canReach()) {
            return path;
        }
        // No path at all with places to stand means the pathfinder couldn't start from here; that passes quickly.
        boolean onlyForNow = path == null && !targets.isEmpty();
        unreachableUntil.put(storage.pos(), golem.level().getGameTime() + (onlyForNow ? FORCED_PLAN_TICKS : UNREACHABLE_TICKS));
        return null;
    }

    private static void claim(StorageIndex index, PathfinderMob golem, Haul haul) {
        index.claims().claim(golem.getUUID(), haul.source(), haul.stack(), haul.amount(), haul.destination(), golem.level().getGameTime());
    }

    /**
     * Idle golems stroll a little, and a random walk ends up anywhere in time. Vanilla golems come back whenever they
     * check their chest; these don't need to look, so they are called back once they stray.
     */
    private void returnHome(PathfinderMob golem, List<Storage> storages) {
        if (golem.isPassenger() || golem.getBrain().hasMemoryValue(MemoryModuleType.WALK_TARGET)) {
            return;
        }
        BlockPos here = golem.blockPosition();
        storages.stream()
                .filter(Storage::isSource)
                .min(Comparator.comparingDouble(source -> source.pos().distSqr(here)))
                .filter(source -> source.pos().distSqr(here) > HOME_DISTANCE * HOME_DISTANCE)
                .map(source -> wayTo(golem, source))
                .ifPresent(way -> golem.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(way.getTarget(), SPEED, 2)));
    }

    // ---- the trip --------------------------------------------------------------------------------------------

    @Override
    protected void tick(ServerLevel level, PathfinderMob golem, long timestamp) {
        if (!TallyConfig.get().enabled) {
            super.tick(level, golem, timestamp);
            return;
        }
        try {
            carryOn(level, golem);
        } catch (RuntimeException fault) {
            giveUp(level, golem, fault);
        }
    }

    private void carryOn(ServerLevel level, PathfinderMob golem) {
        StorageIndex index = Tally.index(level);
        if (phase == Phase.INTERACTING) {
            interact(level, index, golem);
        } else {
            travel(level, index, golem);
        }
        if (haul != null) {
            claim(index, golem, haul);
        }
    }

    private void travel(ServerLevel level, StorageIndex index, PathfinderMob golem) {
        if (level.getGameTime() % REVALIDATE_TICKS == 0 && !isStillGood(index, golem)) {
            planNext(index, golem);
            return;
        }
        if (golem.isPassenger() && !Reach.isBesideRider(golem, stopBlocks)) {
            planNext(index, golem);
            return;
        }
        if (golem.isPassenger() || Reach.isStandingAt(golem, standing)) {
            stopWalking(golem);
            if (!isInUse(level)) {
                arrive(index, golem);
            }
            return;
        }
        if (golem.blockPosition().closerThan(standing, QUEUING_DISTANCE) && isInUse(level)) {
            stopWalking(golem);
            return;
        }
        if (--travelTicksLeft <= 0) {
            unreachableUntil.put(haul.nextStop(), level.getGameTime() + UNREACHABLE_TICKS);
            planNext(index, golem);
            return;
        }
        BehaviorUtils.setWalkAndLookTargetMemories(golem, standing, SPEED, 0);
    }

    /** Whether the trip still makes sense: the items are there, and the destination still takes them. */
    private boolean isStillGood(StorageIndex index, PathfinderMob golem) {
        Storage destination = index.at(haul.destination());
        if (destination == null) {
            return false;
        }
        ItemStack held = golem.getMainHandItem();
        if (haul.isPickup()) {
            Storage source = index.at(haul.source());
            if (!held.isEmpty() || source == null || !source.isSource()
                    || index.claims().available(source, haul.stack(), golem.getUUID()) == 0) {
                return false;
            }
        } else if (!haul.stack().matches(held)) {
            return false;
        }
        if (haul.returning()) {
            return destination.isSource();
        }
        boolean accepted = destination.rule() == null
                ? destination.isEmpty() || destination.holds(haul.stack().sortingItem())
                : destination.match(haul.stack().sortingItem()) != null;
        return accepted && index.claims().room(destination, haul.stack(), haul.stack().maxStackSize(), golem.getUUID()) > 0;
    }

    /** Somebody else has the chest open: players are left alone, and golems take turns. */
    private boolean isInUse(ServerLevel level) {
        Container container = Storage.containerAt(level, haul.nextStop());
        return container != null && !container.getEntitiesWithContainerOpen().isEmpty();
    }

    /** The last look before the lid opens: it only ever opens when something is really going to move. */
    private void arrive(StorageIndex index, PathfinderMob golem) {
        if (!isStillGood(index, golem) || Storage.containerAt(golem.level(), haul.nextStop()) == null) {
            planNext(index, golem);
            return;
        }
        phase = Phase.INTERACTING;
        interactionTicks = 0;
    }

    private void interact(ServerLevel level, StorageIndex index, PathfinderMob golem) {
        Container container = Storage.containerAt(level, haul.nextStop());
        if (container == null) {
            planNext(index, golem);
            return;
        }
        boolean besideChest = golem.isPassenger()
                ? Reach.isBesideRider(golem, stopBlocks) : golem.blockPosition().closerThan(standing, 2.0);
        if (!besideChest) {
            endInteraction(golem);
            return;
        }
        if (interactionTicks == 0 && isInUse(level)) {
            // Another golem arrived in the same tick and was quicker.
            phase = Phase.TRAVELLING;
            return;
        }
        interactionTicks++;
        int visitTicks = TallyConfig.get().interactionTicks;
        golem.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new BlockPosTracker(haul.nextStop()));
        stopWalking(golem);
        if (interactionTicks == OPEN_TICK) {
            openChest(golem, container);
        } else if (interactionTicks == Math.min(SOUND_TICK, visitTicks / 2)) {
            SoundEvent sound = haul.isPickup() ? SoundEvents.COPPER_GOLEM_ITEM_GET : SoundEvents.COPPER_GOLEM_ITEM_DROP;
            golem.playSound(sound);
        } else if (interactionTicks == REACHING_TICKS && visitTicks < SHORT_VISIT_TICKS && golem instanceof CopperGolem copperGolem) {
            copperGolem.setState(CopperGolemState.IDLE);
        }
        if (interactionTicks >= visitTicks) {
            List<Storage> storages = haul.isPickup() ? storagesNear(index, golem) : List.of();
            if (storages == null) {
                // Too much changed around here to read it all in this tick. The lid stays open for one more.
                interactionTicks--;
                return;
            }
            closeChest(golem, container);
            if (haul.isPickup()) {
                takeItems(index, golem, container, storages);
            } else {
                putItems(index, golem, container);
            }
            planNext(index, golem);
        }
    }

    /**
     * Takes what is best to take now rather than what was planned when the lid opened, so that a player reaching into
     * the chest in the meantime doesn't leave the golem with nothing or with something that has no place to go.
     */
    private void takeItems(StorageIndex index, PathfinderMob golem, Container container, List<Storage> storages) {
        Storage source = index.at(haul.source());
        if (source == null || !source.isSource() || !golem.getMainHandItem().isEmpty()) {
            return;
        }
        HaulPlanner planner = new HaulPlanner(golem, index, storages, storage -> !unreachableUntil.containsKey(storage.pos()));
        Haul now = planner.planPickupFrom(source, true);
        if (now == null) {
            return;
        }
        ContainerTransfers.take(container, now.stack(), now.amount(), taken -> golem.setItemSlot(EquipmentSlot.MAINHAND, taken));
        golem.setGuaranteedDrop(EquipmentSlot.MAINHAND);
    }

    /** Unless the sign or the chest changed while the lid was open; then the items stay in hand for the next plan. */
    private void putItems(StorageIndex index, PathfinderMob golem, Container container) {
        if (isStillGood(index, golem)) {
            ItemStack held = golem.getMainHandItem();
            ContainerTransfers.put(container, held);
            golem.setItemSlot(EquipmentSlot.MAINHAND, held);
        }
    }

    /** Goes straight on to the next trip if there is one; otherwise the behaviour ends with this tick. */
    private void planNext(StorageIndex index, PathfinderMob golem) {
        abandon(index, golem);
        if (canWalkOrRide(golem)) {
            haul = plan(index, golem);
        }
        if (haul != null) {
            setOut(golem);
        }
    }

    private void setOut(PathfinderMob golem) {
        phase = Phase.TRAVELLING;
        endInteraction(golem);
    }

    // ---- the golem's body ------------------------------------------------------------------------------------

    private void openChest(PathfinderMob golem, Container container) {
        if (golem instanceof CopperGolem copperGolem) {
            container.startOpen(copperGolem);
            copperGolem.setOpenedChestPos(haul.nextStop());
            copperGolem.setState(haul.isPickup() ? CopperGolemState.GETTING_ITEM : CopperGolemState.DROPPING_ITEM);
        }
    }

    private static void closeChest(PathfinderMob golem, Container container) {
        if (golem instanceof CopperGolem copperGolem) {
            if (container.getEntitiesWithContainerOpen().contains(golem)) {
                container.stopOpen(copperGolem);
            }
            copperGolem.clearOpenedChestPos();
        }
    }

    /**
     * Back to walking around. If a chest is still open, as when the golem is hit while it reaches in, forgetting its
     * position is enough: the chest counts who has it open every few ticks and closes by itself.
     */
    private void endInteraction(PathfinderMob golem) {
        phase = Phase.TRAVELLING;
        interactionTicks = 0;
        if (golem instanceof CopperGolem copperGolem) {
            copperGolem.clearOpenedChestPos();
            copperGolem.setState(CopperGolemState.IDLE);
        }
    }

    private static void stopWalking(PathfinderMob golem) {
        golem.getNavigation().stop();
        golem.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        golem.setXxa(0.0F);
        golem.setYya(0.0F);
        golem.setSpeed(0.0F);
        golem.setDeltaMovement(0.0, golem.getDeltaMovement().y, 0.0);
    }
}
