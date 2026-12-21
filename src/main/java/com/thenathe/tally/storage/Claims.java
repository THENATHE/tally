package com.thenathe.tally.storage;

import java.util.HashMap;
import java.util.Iterator;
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

    /** @param source where the items will be taken from, or null once the golem has them in hand */
    private record Claim(BlockPos source, StackKey stack, int amount, BlockPos destination, long expires) {
    }

    private final Map<UUID, Claim> claims = new HashMap<>();

    /** Sets or renews the golem's only claim. */
    public void claim(UUID golem, BlockPos source, StackKey stack, int amount, BlockPos destination, long gameTime) {
        claims.put(golem, new Claim(source, stack, amount, destination, gameTime + LIFETIME));
    }

    public void release(UUID golem) {
        claims.remove(golem);
    }

    /** True if any claim ran out. */
    boolean expire(long gameTime) {
        boolean expired = false;
        for (Iterator<Claim> iterator = claims.values().iterator(); iterator.hasNext(); ) {
            if (iterator.next().expires() < gameTime) {
                iterator.remove();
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
        for (Map.Entry<UUID, Claim> entry : claims.entrySet()) {
            Claim claim = entry.getValue();
            if (!entry.getKey().equals(golem) && source.pos().equals(claim.source()) && claim.stack().equals(stack)) {
                available -= claim.amount();
            }
        }
        return Math.max(0, available);
    }

    /** How many of these still fit once everything other golems are bringing has arrived. */
    public int room(Storage destination, StackKey stack, int maxStackSize, UUID golem) {
        int emptySlots = destination.emptySlots();
        int sameStack = 0;
        for (Map.Entry<UUID, Claim> entry : claims.entrySet()) {
            Claim claim = entry.getValue();
            if (entry.getKey().equals(golem) || !destination.pos().equals(claim.destination())) {
                continue;
            }
            if (claim.stack().equals(stack)) {
                sameStack += claim.amount();
            } else {
                emptySlots--;
            }
        }
        return Math.max(0, destination.roomOnStacks(stack) + Math.max(0, emptySlots) * maxStackSize - sameStack);
    }

    /** Whether another golem is bringing this item to the chest. */
    public boolean isComing(Storage destination, Item item, UUID golem) {
        return claims.entrySet().stream().anyMatch(entry -> !entry.getKey().equals(golem)
                && destination.pos().equals(entry.getValue().destination()) && entry.getValue().stack().sortingItem() == item);
    }

    /** Whether another golem is bringing anything to the chest. */
    public boolean isAnythingComing(Storage destination, UUID golem) {
        return claims.entrySet().stream().anyMatch(entry -> !entry.getKey().equals(golem)
                && destination.pos().equals(entry.getValue().destination()));
    }
}
