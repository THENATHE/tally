package com.thenathe.tally.storage;

import com.thenathe.tally.config.TallyConfig;
import com.thenathe.tally.ledger.Ledger;
import com.thenathe.tally.rules.ChestRule;
import com.thenathe.tally.rules.Specificity;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A chest as golems see it: both halves of a double chest together, with the rule its signs and ledgers make. A
 * short-lived view of the index; planning makes new ones each time.
 */
public final class Storage {
    private final StorageCell first;
    private final StorageCell second;
    private final ChestRule<Item> rule;
    private final boolean closedToOthers;

    /**
     * @param second         the other half of a double chest, or null
     * @param closedToOthers whether the rule keeps out what it doesn't ask for. A sign's does, a ledger's list doesn't
     */
    Storage(StorageCell first, StorageCell second, ChestRule<Item> rule, boolean closedToOthers) {
        this.first = first;
        this.second = second;
        this.rule = rule;
        this.closedToOthers = closedToOthers;
    }

    /** The block that stands for the whole chest; the same one whichever half was asked about. */
    public BlockPos pos() {
        return first.pos;
    }

    public List<BlockPos> blocks() {
        return second == null ? List.of(first.pos) : List.of(first.pos, second.pos);
    }

    public boolean isSource() {
        return first.kind() == StorageCell.Kind.SOURCE;
    }

    public boolean isChest() {
        return first.kind() == StorageCell.Kind.CHEST;
    }

    public boolean isBarrel() {
        return first.kind() == StorageCell.Kind.BARREL;
    }

    /** Whether golems put things into this kind of block, given a sign that asks for them. */
    public boolean isDestination() {
        return isChest() || isBarrel() && TallyConfig.get().barrels != TallyConfig.Barrels.NONE;
    }

    /** What signs and ledgers ask for together, or null when the chest has none that says anything golems understand. */
    public ChestRule<Item> rule() {
        return rule;
    }

    public Specificity match(Item item) {
        return rule == null ? null : rule.specificityOf(item);
    }

    /** Whether only what the rule asks for gets in, so that holding an item already or being empty makes no difference. */
    public boolean takesOnlyByRule() {
        return closedToOthers || isBarrel() && TallyConfig.get().barrels != TallyConfig.Barrels.ALL;
    }

    public boolean accepts(Item item) {
        return match(item) != null || !takesOnlyByRule() && (isEmpty() || holds(item));
    }

    /** The ledgers inside, whether or not the settings let them count. */
    public List<Ledger> ledgers() {
        return ledgersIn(first, second);
    }

    static List<Ledger> ledgersIn(StorageCell first, StorageCell second) {
        List<Ledger> ledgers = first.contents().ledgers;
        if (second == null || second.contents().ledgers.isEmpty()) {
            return ledgers;
        }
        List<Ledger> both = new ArrayList<>(ledgers);
        both.addAll(second.contents().ledgers);
        return both;
    }

    /** Every kind of stack inside, in slot order, without ledgers. */
    public Set<StackKey> stacks() {
        if (second == null) {
            return first.contents().amounts.keySet();
        }
        Set<StackKey> stacks = new LinkedHashSet<>(first.contents().amounts.keySet());
        stacks.addAll(second.contents().amounts.keySet());
        return stacks;
    }

    public boolean holds(Item item) {
        return first.contents().items.contains(item) || second != null && second.contents().items.contains(item);
    }

    public boolean isEmpty() {
        return holdsNothing(first) && (second == null || holdsNothing(second));
    }

    /** A ledger keeps a chest from being an empty one, but only while ledgers count. Switched off, they change nothing. */
    private static boolean holdsNothing(StorageCell cell) {
        ContainerContents contents = cell.contents();
        return contents.amounts.isEmpty() && (contents.ledgers.isEmpty() || !TallyConfig.get().ledgers);
    }

    public int count(StackKey stack) {
        return amount(first, stack).count() + (second == null ? 0 : amount(second, stack).count());
    }

    /** How many more fit on stacks that are already there. */
    public int roomOnStacks(StackKey stack) {
        return amount(first, stack).roomOnStacks() + (second == null ? 0 : amount(second, stack).roomOnStacks());
    }

    public int emptySlots() {
        return first.contents().emptySlots + (second == null ? 0 : second.contents().emptySlots);
    }

    private static ContainerContents.Amount amount(StorageCell cell, StackKey stack) {
        return cell.contents().amounts.getOrDefault(stack, ContainerContents.Amount.NONE);
    }

    public long lastChange() {
        return second == null ? first.lastChange : Math.max(first.lastChange, second.lastChange);
    }

    public long changesSince() {
        return second == null ? first.changesSince : Math.max(first.changesSince, second.changesSince);
    }

    /** The real container, both halves for a double chest; null if it is gone, unloaded or can't be opened. */
    public Container open(Level level) {
        return containerAt(level, pos());
    }

    public static Container containerAt(Level level, BlockPos pos) {
        // Asking for a block in a chunk on its way out would load it again, and hold up the server for that.
        if (!level.isLoaded(pos)) {
            return null;
        }
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof ChestBlock chest) {
            return ChestBlock.getContainer(chest, state, level, pos, false);
        }
        BlockEntity blockEntity = level.getBlockEntity(pos);
        return blockEntity instanceof Container container ? container : null;
    }
}
