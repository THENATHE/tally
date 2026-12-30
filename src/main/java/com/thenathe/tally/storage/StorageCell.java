package com.thenathe.tally.storage;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

/**
 * One loaded chest or barrel block in the index. Change hooks only mark it stale; the block entity is read again the
 * next time somebody asks, so a busy hopper line costs nothing while no golem is looking.
 */
final class StorageCell {
    enum Kind {
        /** A copper chest: golems take from it. */
        SOURCE,
        /** A chest or trapped chest: golems put things in. */
        CHEST,
        BARREL,
        /** Something golems leave alone. */
        OTHER
    }

    final BaseContainerBlockEntity blockEntity;
    final BlockPos pos;
    private Kind kind;
    private BlockPos otherHalf;
    private ContainerContents contents = ContainerContents.NONE;
    private boolean usable;
    private boolean stale = true;
    /** When the contents last changed, and when the current run of changes began. */
    long lastChange;
    long changesSince;

    StorageCell(BaseContainerBlockEntity blockEntity) {
        this.blockEntity = blockEntity;
        this.pos = blockEntity.getBlockPos().immutable();
        readState();
    }

    /** Takes the block's kind and double chest partner from its state. */
    void readState() {
        BlockState state = blockEntity.getBlockState();
        if (state.is(BlockTags.COPPER_CHESTS)) {
            kind = Kind.SOURCE;
        } else if (state.is(Blocks.CHEST) || state.is(Blocks.TRAPPED_CHEST)) {
            kind = Kind.CHEST;
        } else {
            kind = state.is(Blocks.BARREL) ? Kind.BARREL : Kind.OTHER;
        }
        boolean isDouble = kind != Kind.OTHER && state.getValueOrElse(ChestBlock.TYPE, ChestType.SINGLE) != ChestType.SINGLE;
        otherHalf = isDouble ? ChestBlock.getConnectedBlockPos(pos, state) : null;
    }

    /** What ledgers say depends on the settings, like signs. Reading the chest again counts that work toward a tick's budget. */
    void rulesChanged() {
        readState();
        stale |= !contents.ledgers.isEmpty();
    }

    void contentsChanged(long gameTime, int settleTicks) {
        stale = true;
        if (gameTime - lastChange >= settleTicks) {
            changesSince = gameTime;
        }
        lastChange = gameTime;
    }

    boolean isStale() {
        return stale;
    }

    /** Locked chests are off limits, and asking an unopened loot chest for its items would roll the loot. */
    private boolean canBeUsed() {
        boolean unopenedLoot = blockEntity instanceof RandomizableContainer container && container.getLootTable() != null;
        return !unopenedLoot && !blockEntity.isLocked();
    }

    /** Whether the chest was locked, unlocked or first opened since it was last read. */
    boolean usabilityChanged() {
        return usable != canBeUsed();
    }

    void refresh() {
        usable = canBeUsed();
        contents = usable ? ContainerContents.read(blockEntity) : ContainerContents.NONE;
        stale = false;
    }

    Kind kind() {
        return kind;
    }

    BlockPos otherHalf() {
        return otherHalf;
    }

    boolean isUsable() {
        return usable;
    }

    ContainerContents contents() {
        return contents;
    }
}
