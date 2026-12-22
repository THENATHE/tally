package com.thenathe.tally.storage;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;

/**
 * Who is about to move what. A golem's plan counts the others' claims as if they were already done, so two golems
 * never walk for the same stack or the same last free slot. Claims run out by themselves, which covers golems that
 * die or unload on the way. They are not saved: after a restart every golem simply plans again.
 */
public final class Claims {
    private static final int LIFETIME = 100;

    private static final class Claim {
        final UUID golem;
        /** Where the items will be taken from, or null once the golem has them in hand. */
        final BlockPos source;
        final StackKey stack;
        final int amount;
        final BlockPos destination;
        long expires;

        Claim(UUID golem, BlockPos source, StackKey stack, int amount, BlockPos destination) {
            this.golem = golem;
            this.source = source;
            this.stack = stack;
            this.amount = amount;
            this.destination = destination;
        }

        boolean isFor(BlockPos source, StackKey stack, int amount, BlockPos destination) {
            return this.amount == amount && destination.equals(this.destination) && stack.equals(this.stack)
                    && (source == null ? this.source == null : source.equals(this.source));
        }
    }

    private final Map<UUID, Claim> claims = new HashMap<>();
    /** The same claims by chest. A plan asks about every chest for every item, and hardly any chest has a claim. */
    private final Map<BlockPos, List<Claim>> bySource = new HashMap<>();
    private final Map<BlockPos, List<Claim>> byDestination = new HashMap<>();

    /** Sets or renews the golem's only claim. */
    public void claim(UUID golem, BlockPos source, StackKey stack, int amount, BlockPos destination, long gameTime) {
        Claim claim = claims.get(golem);
        if (claim == null || !claim.isFor(source, stack, amount, destination)) {
            release(golem);
            claim = new Claim(golem, source, stack, amount, destination);
            claims.put(golem, claim);
            if (source != null) {
                bySource.computeIfAbsent(source, unused -> new ArrayList<>()).add(claim);
            }
            byDestination.computeIfAbsent(destination, unused -> new ArrayList<>()).add(claim);
        }
        claim.expires = gameTime + LIFETIME;
    }

    public void release(UUID golem) {
        Claim claim = claims.remove(golem);
        if (claim != null) {
            forget(claim);
        }
    }

    private void forget(Claim claim) {
        if (claim.source != null) {
            removeFrom(bySource, claim.source, claim);
        }
        removeFrom(byDestination, claim.destination, claim);
    }

    private static void removeFrom(Map<BlockPos, List<Claim>> claimsByChest, BlockPos chest, Claim claim) {
        List<Claim> claims = claimsByChest.get(chest);
        claims.remove(claim);
        if (claims.isEmpty()) {
            claimsByChest.remove(chest);
        }
    }

    /** True if any claim ran out. */
    boolean expire(long gameTime) {
        if (claims.isEmpty()) {
            return false;
        }
        boolean expired = false;
        for (Iterator<Claim> iterator = claims.values().iterator(); iterator.hasNext(); ) {
            Claim claim = iterator.next();
            if (claim.expires < gameTime) {
                iterator.remove();
                forget(claim);
                expired = true;
            }
        }
        return expired;
    }

    public int size() {
        return claims.size();
    }

    /** How many of these are in the chest and not spoken for by another golem. */
    public int available(Storage source, StackKey stack, UUID golem) {
        int available = source.count(stack);
        for (Claim claim : bySource.getOrDefault(source.pos(), List.of())) {
            if (!claim.golem.equals(golem) && claim.stack.equals(stack)) {
                available -= claim.amount;
            }
        }
        return Math.max(0, available);
    }

    /** How many of these still fit once everything other golems are bringing has arrived. */
    public int room(Storage destination, StackKey stack, int maxStackSize, UUID golem) {
        int emptySlots = destination.emptySlots();
        int sameStack = 0;
        for (Claim claim : byDestination.getOrDefault(destination.pos(), List.of())) {
            if (claim.golem.equals(golem)) {
                continue;
            }
            if (claim.stack.equals(stack)) {
                sameStack += claim.amount;
            } else {
                emptySlots--;
            }
        }
        return Math.max(0, destination.roomOnStacks(stack) + Math.max(0, emptySlots) * maxStackSize - sameStack);
    }

    /** Whether another golem is bringing this item to the chest. */
    public boolean isComing(Storage destination, Item item, UUID golem) {
        for (Claim claim : byDestination.getOrDefault(destination.pos(), List.of())) {
            if (!claim.golem.equals(golem) && claim.stack.sortingItem() == item) {
                return true;
            }
        }
        return false;
    }

    /** Whether another golem is bringing anything to the chest. */
    public boolean isAnythingComing(Storage destination, UUID golem) {
        for (Claim claim : byDestination.getOrDefault(destination.pos(), List.of())) {
            if (!claim.golem.equals(golem)) {
                return true;
            }
        }
        return false;
    }
}
