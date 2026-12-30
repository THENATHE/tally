package com.thenathe.tally.golem;

import com.thenathe.tally.config.TallyConfig;
import com.thenathe.tally.ledger.Ledger;
import com.thenathe.tally.planning.DestinationOption;
import com.thenathe.tally.planning.DestinationRanking;
import com.thenathe.tally.rules.Specificity;
import com.thenathe.tally.storage.Claims;
import com.thenathe.tally.storage.StackKey;
import com.thenathe.tally.storage.Storage;
import com.thenathe.tally.storage.StorageIndex;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Decides what one golem moves next, from the index alone. The only thing looked up in the world is whether the
 * chosen chest can be opened. The caller checks the way there, and plans again without a chest it can't get to.
 */
final class HaulPlanner {
    private final ServerLevel level;
    private final PathfinderMob golem;
    private final Claims claims;
    private final List<Storage> storages;
    private final Predicate<Storage> worthTrying;
    private final Map<StackKey, List<DestinationOption<Storage>>> rankedDestinations = new HashMap<>();
    private boolean waitingForMore;

    /**
     * @param storages    the chests in the golem's working area
     * @param worthTrying false for chests the golem has already failed to walk to
     */
    HaulPlanner(PathfinderMob golem, StorageIndex index, List<Storage> storages, Predicate<Storage> worthTrying) {
        this.level = (ServerLevel) golem.level();
        this.golem = golem;
        this.claims = index.claims();
        this.storages = storages;
        this.worthTrying = worthTrying;
    }

    /** True if something could be moved but its chest is still being filled, so it's worth looking again soon. */
    boolean isWaitingForMore() {
        return waitingForMore;
    }

    /** The next thing to fetch from the nearest copper chest that has anything to sort, or null. */
    Haul planPickup() {
        List<Storage> sources = new ArrayList<>(storages.stream().filter(Storage::isSource).toList());
        sources.sort(Comparator.comparingDouble(source -> distance(source, golem.blockPosition())));
        for (Storage source : sources) {
            Haul haul = canUse(source) ? planPickupFrom(source, false) : null;
            if (haul != null) {
                return haul;
            }
        }
        return null;
    }

    /**
     * The largest load the golem can take from this chest, or null if nothing in it has a place to go.
     *
     * @param evenIfFilling whether to take things at once although the chest is still being filled
     */
    Haul planPickupFrom(Storage source, boolean evenIfFilling) {
        rankedDestinations.clear();
        Haul best = null;
        boolean settled = evenIfFilling || isSettled(source);
        for (StackKey stack : source.stacks()) {
            int maxStackSize = stack.maxStackSize();
            int load = loadSize(maxStackSize);
            int available = Math.min(claims.available(source, stack, golem.getUUID()), load);
            if (available == 0 || best != null && available <= best.amount()) {
                continue;
            }
            DestinationOption<Storage> destination = bestDestination(stack, maxStackSize, source.pos());
            if (destination == null) {
                continue;
            }
            int amount = Math.min(available, destination.room());
            if (!settled && amount < load) {
                waitingForMore = true;
                continue;
            }
            if (best == null || amount > best.amount()) {
                best = new Haul(source.pos(), stack, amount, destination.storage().pos(), false);
            }
        }
        return best;
    }

    /** Where to bring what the golem already holds; back into a copper chest if nothing else takes it, or null. */
    Haul planDelivery(ItemStack held) {
        StackKey stack = StackKey.of(held);
        // Golems never take a ledger. One that was put in its hand goes to a copper chest, where it says nothing.
        DestinationOption<Storage> destination = Ledger.is(held) ? null : bestDestination(stack, held.getMaxStackSize(), golem.blockPosition());
        if (destination != null) {
            return new Haul(null, stack, held.getCount(), destination.storage().pos(), false);
        }
        return storages.stream()
                .filter(storage -> storage.isSource() && room(storage, stack, held.getMaxStackSize()) > 0)
                .sorted(Comparator.comparingDouble(storage -> distance(storage, golem.blockPosition())))
                .filter(this::canUse)
                .findFirst()
                .map(storage -> new Haul(null, stack, held.getCount(), storage.pos(), true))
                .orElse(null);
    }

    private static int loadSize(int maxStackSize) {
        int limit = TallyConfig.get().carryAmount;
        return limit == 0 ? maxStackSize : Math.min(limit, maxStackSize);
    }

    /**
     * Someone filling a chest by hand, or a hopper dropping in one item at a time, would otherwise have a golem
     * running for every single item. A chest that never comes to rest is emptied every five settling times anyway.
     */
    private boolean isSettled(Storage source) {
        long now = level.getGameTime();
        int settleTicks = TallyConfig.get().settleTicks;
        return now - source.lastChange() >= settleTicks || now - source.changesSince() >= settleTicks * 5L;
    }

    private DestinationOption<Storage> bestDestination(StackKey stack, int maxStackSize, BlockPos from) {
        List<DestinationOption<Storage>> ranked = rankedDestinations.computeIfAbsent(stack, unused -> rank(stack, maxStackSize, from));
        for (DestinationOption<Storage> option : ranked) {
            if (canUse(option.storage())) {
                return option;
            }
        }
        return null;
    }

    private List<DestinationOption<Storage>> rank(StackKey stack, int maxStackSize, BlockPos from) {
        List<DestinationOption<Storage>> options = new ArrayList<>();
        UUID self = golem.getUUID();
        Item item = stack.sortingItem();
        for (Storage storage : storages) {
            if (!takesItems(storage)) {
                continue;
            }
            Specificity match = storage.match(item);
            boolean asked = match != null;
            if (!asked && storage.takesOnlyByRule()) {
                continue;
            }
            boolean holds = storage.holds(item) || claims.isComing(storage, item, self);
            boolean empty = storage.isEmpty() && !claims.isAnythingComing(storage, self);
            if (!asked && !holds && !empty) {
                // Most chests of a hall, for most items; working out room and distance would be wasted on them.
                continue;
            }
            options.add(new DestinationOption<>(storage, asked, match, holds, empty, room(storage, stack, maxStackSize), distance(storage, from)));
        }
        return DestinationRanking.rank(options, Comparator.comparing(Storage::pos));
    }

    /** Not known to be out of reach, and nothing holds the lid down. */
    private boolean canUse(Storage storage) {
        return worthTrying.test(storage) && storage.open(level) != null;
    }

    private int room(Storage storage, StackKey stack, int maxStackSize) {
        return claims.room(storage, stack, maxStackSize, golem.getUUID());
    }

    private static boolean takesItems(Storage storage) {
        if (storage.isChest()) {
            return true;
        }
        return storage.isBarrel() && switch (TallyConfig.get().barrels) {
            case ALL -> true;
            case SIGNED -> storage.rule() != null;
            case NONE -> false;
        };
    }

    private static double distance(Storage storage, BlockPos from) {
        double nearest = Double.MAX_VALUE;
        for (BlockPos block : storage.blocks()) {
            nearest = Math.min(nearest, block.distSqr(from));
        }
        return nearest;
    }
}
