package com.thenathe.tally.storage;

import com.thenathe.tally.Tally;
import com.thenathe.tally.config.TallyConfig;
import com.thenathe.tally.ledger.Ledger;
import com.thenathe.tally.rules.ChestRule;
import com.thenathe.tally.rules.LineStatus;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * What every loaded chest in a level holds and what its signs say: the memory all golems share.
 *
 * <p>Nothing here scans the world. Block entity events add and remove entries, a hook on
 * {@link BlockEntity#setChanged()} marks them stale, and stale entries are read again when a golem next asks, within
 * a budget per tick. Each change also raises the revision of its chunk, which lets an idle golem tell with a few map
 * lookups that nothing happened near it.
 */
public final class StorageIndex {
    /** Chests read again in one tick, over all golems. */
    private static final int REFRESHES_PER_TICK = 256;
    /** What a ledger adds to that: a full one takes about as long to read as this many chests. */
    private static final int REFRESHES_PER_LEDGER = 4;
    /** How much sign text is made into rules in one tick, by {@link SignEntry#readingCost()}: 64 ordinary signs. */
    private static final int SIGN_READING_PER_TICK = 64;
    private static final int SIGNS_RESTYLED_PER_TICK = 64;

    private static final class ChunkEntries {
        final Map<BlockPos, StorageCell> cells = new LinkedHashMap<>();
        final Map<BlockPos, SignEntry> signs = new HashMap<>();
        long revision;
    }

    private final ServerLevel level;
    private final Long2ObjectOpenHashMap<ChunkEntries> chunks = new Long2ObjectOpenHashMap<>();
    private final Map<BlockPos, Set<SignEntry>> signsByBlock = new HashMap<>();
    private final Claims claims = new Claims();
    /** Signs whose colours may be out of date. A set, so a sign waits in line only once. */
    private final Set<SignEntry> signsToRestyle = new LinkedHashSet<>();
    private long revision = 1;
    private int refreshesLeft = REFRESHES_PER_TICK;
    private int signReadingLeft = SIGN_READING_PER_TICK;
    private long totalRefreshes;
    private long totalPlans;

    public StorageIndex(ServerLevel level) {
        this.level = level;
    }

    public Claims claims() {
        return claims;
    }

    // ---- keeping up with the world ---------------------------------------------------------------------------

    public void chunkLoaded(LevelChunk chunk) {
        ChunkEntries entries = new ChunkEntries();
        entries.revision = ++revision;
        chunks.put(chunk.getPos().pack(), entries);
        chunk.getBlockEntities().values().forEach(this::added);
        restyleSignsAlongBorder(chunk.getPos());
    }

    public void chunkUnloaded(ChunkPos pos) {
        ChunkEntries entries = chunks.get(pos.pack());
        if (entries != null) {
            List.copyOf(entries.signs.values()).forEach(sign -> removed(sign.blockEntity));
            chunks.remove(pos.pack());
            revision++;
        }
    }

    /** Ignored until the chunk itself has loaded; {@link #chunkLoaded} picks up everything that came with it. */
    public void added(BlockEntity blockEntity) {
        ChunkEntries entries = entriesAt(blockEntity.getBlockPos());
        if (entries == null) {
            return;
        }
        if (blockEntity instanceof ChestBlockEntity || blockEntity instanceof BarrelBlockEntity) {
            StorageCell cell = new StorageCell((BaseContainerBlockEntity) blockEntity);
            cell.contentsChanged(level.getGameTime(), 0);
            entries.cells.put(cell.pos, cell);
            storageChanged(cell.pos);
            restyleSignsOn(cell);
        } else if (blockEntity instanceof SignBlockEntity sign) {
            SignEntry entry = new SignEntry(sign);
            SignEntry previous = entries.signs.put(entry.pos, entry);
            if (previous != null) {
                detach(previous);
            }
            attach(entry);
        }
    }

    public void removed(BlockEntity blockEntity) {
        ChunkEntries entries = entriesAt(blockEntity.getBlockPos());
        if (entries == null) {
            return;
        }
        // A replaced block entity can be reported after its successor was added, so only an exact match goes.
        StorageCell cell = entries.cells.get(blockEntity.getBlockPos());
        if (cell != null && cell.blockEntity == blockEntity) {
            entries.cells.remove(cell.pos);
            storageChanged(cell.pos);
            restyleSignsOn(cell);
        }
        SignEntry sign = entries.signs.get(blockEntity.getBlockPos());
        if (sign != null && sign.blockEntity == blockEntity) {
            entries.signs.remove(sign.pos);
            signsToRestyle.remove(sign);
            detach(sign);
        }
    }

    /** Called for every {@code setChanged()}: contents, sign text, lock or name. */
    public void changed(BlockEntity blockEntity) {
        ChunkEntries entries = entriesAt(blockEntity.getBlockPos());
        if (entries == null) {
            return;
        }
        if (blockEntity instanceof SignBlockEntity) {
            SignEntry sign = entries.signs.get(blockEntity.getBlockPos());
            if (sign != null) {
                sign.textChanged();
                signChanged(sign);
            }
            return;
        }
        StorageCell cell = entries.cells.get(blockEntity.getBlockPos());
        if (cell != null) {
            cell.contentsChanged(level.getGameTime(), TallyConfig.get().settleTicks);
            entries.revision = ++revision;
            if (cell.usabilityChanged()) {
                restyleSignsOn(cell);
            }
        }
    }

    /** The block changed but kept its block entity: chests joining or parting, copper ageing, signs turning. */
    public void stateChanged(BlockEntity blockEntity) {
        ChunkEntries entries = entriesAt(blockEntity.getBlockPos());
        if (entries == null) {
            return;
        }
        StorageCell cell = entries.cells.get(blockEntity.getBlockPos());
        if (cell != null) {
            restyleSignsOn(cell);
            cell.readState();
            storageChanged(cell.pos);
            restyleSignsOn(cell);
        }
        SignEntry sign = entries.signs.get(blockEntity.getBlockPos());
        if (sign != null) {
            detach(sign);
            sign.readState();
            attach(sign);
        }
    }

    /** Settings, aliases or tags changed: every rule may mean something else now. */
    public void rulesChanged() {
        revision++;
        for (ChunkEntries entries : chunks.values()) {
            entries.revision = revision;
            entries.cells.values().forEach(StorageCell::rulesChanged);
            for (SignEntry sign : entries.signs.values()) {
                if (sign.shown != null && !sign.shown.equals(SignLines.PLAIN)) {
                    sign.shown = SignLines.OUTDATED;
                }
                signsToRestyle.add(sign);
            }
        }
    }

    /** Makes golems nearby look at their plans again. */
    public void storageChanged(BlockPos pos) {
        ChunkEntries entries = entriesAt(pos);
        if (entries != null) {
            entries.revision = ++revision;
        }
    }

    private void attach(SignEntry sign) {
        for (BlockPos block : sign.attachedTo) {
            signsByBlock.computeIfAbsent(block, unused -> new LinkedHashSet<>()).add(sign);
        }
        signChanged(sign);
    }

    private void detach(SignEntry sign) {
        for (BlockPos block : sign.attachedTo) {
            Set<SignEntry> signs = signsByBlock.get(block);
            if (signs != null) {
                signs.remove(sign);
                if (signs.isEmpty()) {
                    signsByBlock.remove(block);
                }
            }
            storageChanged(block);
        }
    }

    private void signChanged(SignEntry sign) {
        sign.attachedTo.forEach(this::storageChanged);
        signsToRestyle.add(sign);
    }

    private ChunkEntries entriesAt(BlockPos pos) {
        return chunks.get(ChunkPos.pack(pos));
    }

    private StorageCell cellAt(BlockPos pos) {
        ChunkEntries entries = entriesAt(pos);
        return entries == null ? null : entries.cells.get(pos);
    }

    // ---- once a tick -----------------------------------------------------------------------------------------

    public void tick() {
        refreshesLeft = REFRESHES_PER_TICK;
        signReadingLeft = SIGN_READING_PER_TICK;
        if (claims.expire(level.getGameTime())) {
            // A claim that ran out frees its items without any chest changing.
            revision++;
            chunks.values().forEach(entries -> entries.revision = revision);
        }
        if (!signsToRestyle.isEmpty()) {
            restyleSigns();
        }
    }

    // ---- what golems ask -------------------------------------------------------------------------------------

    public long revision() {
        return revision;
    }

    /** The newest change in the chunks within {@code radius} blocks. */
    public long revisionNear(BlockPos center, int radius) {
        long newest = 0;
        for (ChunkEntries entries : chunksNear(center, radius)) {
            newest = Math.max(newest, entries.revision);
        }
        return newest;
    }

    private List<ChunkEntries> chunksNear(BlockPos center, int radius) {
        List<ChunkEntries> near = new ArrayList<>();
        int maxX = SectionPos.blockToSectionCoord(center.getX() + radius);
        int maxZ = SectionPos.blockToSectionCoord(center.getZ() + radius);
        for (int x = SectionPos.blockToSectionCoord(center.getX() - radius); x <= maxX; x++) {
            for (int z = SectionPos.blockToSectionCoord(center.getZ() - radius); z <= maxZ; z++) {
                ChunkEntries entries = chunks.get(ChunkPos.pack(x, z));
                if (entries != null) {
                    near.add(entries);
                }
            }
        }
        return near;
    }

    /**
     * Every chest golems may use within the box around {@code center}, or null if this tick's budget for reading
     * chests and signs ran out first; the next tick carries on where this one stopped.
     */
    public List<Storage> near(BlockPos center, int horizontalRadius, int verticalRadius) {
        totalPlans++;
        List<Storage> found = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        for (ChunkEntries entries : chunksNear(center, horizontalRadius)) {
            for (StorageCell cell : entries.cells.values()) {
                if (cell.kind() == StorageCell.Kind.OTHER || !isWithin(cell.pos, center, horizontalRadius, verticalRadius)) {
                    continue;
                }
                if (refreshesLeft <= 0 && isStale(cell) || signReadingLeft <= 0 && hasUnreadSign(cell)) {
                    return null;
                }
                Storage storage = storageOf(cell);
                if (storage != null && seen.add(storage.pos())) {
                    found.add(storage);
                }
            }
        }
        return found;
    }

    private static boolean isWithin(BlockPos pos, BlockPos center, int horizontalRadius, int verticalRadius) {
        return Math.abs(pos.getX() - center.getX()) <= horizontalRadius
                && Math.abs(pos.getZ() - center.getZ()) <= horizontalRadius
                && Math.abs(pos.getY() - center.getY()) <= verticalRadius;
    }

    private boolean isStale(StorageCell cell) {
        StorageCell other = cell.otherHalf() == null ? null : cellAt(cell.otherHalf());
        return cell.isStale() || other != null && other.isStale();
    }

    private boolean hasUnreadSign(StorageCell cell) {
        if (!TallyConfig.get().signRules) {
            return false;
        }
        for (SignEntry sign : signsOn(cell.pos, cell.otherHalf())) {
            if (!sign.isRead()) {
                return true;
            }
        }
        return false;
    }

    /** The chest at a block, up to date, or null if there is none golems can use. */
    public Storage at(BlockPos pos) {
        StorageCell cell = cellAt(pos);
        return cell == null || cell.kind() == StorageCell.Kind.OTHER ? null : storageOf(cell);
    }

    /** Whether there is a chest or barrel at a block, including those {@link #at} has nothing to say about. */
    public boolean isKnown(BlockPos pos) {
        StorageCell cell = cellAt(pos);
        return cell != null && cell.kind() != StorageCell.Kind.OTHER;
    }

    private Storage storageOf(StorageCell cell) {
        StorageCell other = null;
        if (cell.otherHalf() != null) {
            other = cellAt(cell.otherHalf());
            if (other == null || !cell.pos.equals(other.otherHalf())) {
                return null;
            }
        }
        if (!isSettled(cell) || other != null && !isSettled(other)) {
            return null;
        }
        refreshIfStale(cell);
        if (other != null) {
            refreshIfStale(other);
        }
        if (!cell.isUsable() || other != null && !other.isUsable()) {
            return null;
        }
        boolean cellFirst = other == null || cell.pos.compareTo(other.pos) < 0;
        return cellFirst ? withRule(cell, other) : withRule(other, cell);
    }

    /**
     * Signs and ledgers make one statement, and a ledger is read as if its list were written on a sign. The one
     * difference: a chest with nothing but lists goes on taking what it holds, like a chest without a sign. A ledger
     * whose name is a rule is as good as a sign.
     */
    private Storage withRule(StorageCell first, StorageCell second) {
        ChestRule<Item> signs = ruleOfSigns(first, second);
        List<Ledger> ledgers = TallyConfig.get().ledgers ? Storage.ledgersIn(first, second) : List.of();
        if (ledgers.isEmpty()) {
            return new Storage(first, second, signs, signs != null);
        }
        List<String> names = new ArrayList<>();
        List<String> lists = new ArrayList<>();
        for (Ledger ledger : ledgers) {
            // As with a label on a sign, a name that isn't understood must not count as a line.
            if (!ledger.rule().isEmpty() && Tally.rules().rule(ledger.ruleLines()).isRule()) {
                names.addAll(ledger.ruleLines());
            }
            lists.addAll(ledger.listLines());
        }
        ChestRule<Item> written = together(signs, names);
        ChestRule<Item> all = together(written, lists);
        // Of a list of nothing but items whose mod is gone, no rule is left.
        return new Storage(first, second, all != null && all.isRule() ? all : null, written != null);
    }

    private static ChestRule<Item> together(ChestRule<Item> rule, List<String> more) {
        if (more.isEmpty()) {
            return rule;
        }
        List<String> lines = new ArrayList<>(rule == null ? List.of() : rule.lines());
        lines.addAll(more);
        return Tally.rules().rule(lines);
    }

    private void refreshIfStale(StorageCell cell) {
        if (cell.isStale()) {
            cell.refresh();
            // A chest with ledgers takes longer, since their lists become rules.
            refreshesLeft -= 1 + cell.contents().ledgers.size() * REFRESHES_PER_LEDGER;
            totalRefreshes++;
        }
    }

    /**
     * Whether every chunk next to the block is in the index. A chest on the edge of the loaded area may have its sign
     * in a chunk that isn't loaded yet, and filling it as if it had none would undo the player's sorting.
     */
    private boolean isSettled(StorageCell cell) {
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            if (entriesAt(cell.pos.relative(direction)) == null) {
                return false;
            }
        }
        return true;
    }

    /** @param other the other half of a double chest, or null */
    private ChestRule<Item> ruleOfSigns(StorageCell cell, StorageCell other) {
        if (!TallyConfig.get().signRules) {
            return null;
        }
        ChestRule<Item> first = null;
        List<String> lines = null;
        for (SignEntry sign : signsOn(cell.pos, other == null ? null : other.pos)) {
            ChestRule<Item> rule = ruleOf(sign);
            // A label on a sign of its own must not count as a line of the rule beside it.
            if (!rule.isRule()) {
                continue;
            }
            if (first == null) {
                first = rule;
                continue;
            }
            if (lines == null) {
                lines = new ArrayList<>(first.lines());
            }
            lines.addAll(rule.lines());
        }
        return lines == null ? first : Tally.rules().rule(lines);
    }

    private ChestRule<Item> ruleOf(SignEntry sign) {
        if (!sign.isRead()) {
            signReadingLeft -= sign.readingCost();
        }
        return sign.rule();
    }

    /** @param otherHalf the other block of a double chest, or null */
    private Set<SignEntry> signsOn(BlockPos chest, BlockPos otherHalf) {
        Set<SignEntry> signs = signsByBlock.getOrDefault(chest, Set.of());
        Set<SignEntry> others = otherHalf == null ? Set.of() : signsByBlock.getOrDefault(otherHalf, Set.of());
        if (others.isEmpty() || signs.isEmpty()) {
            return others.isEmpty() ? signs : others;
        }
        Set<SignEntry> all = new LinkedHashSet<>(signs);
        all.addAll(others);
        return all;
    }

    /** The first chest golems sort into that this sign is attached to, or null. */
    public Storage destinationOf(SignBlockEntity sign) {
        for (BlockPos block : SignAttachment.attachedTo(sign.getBlockState(), sign.getBlockPos())) {
            Storage storage = at(block);
            if (storage != null && storage.isDestination()) {
                return storage;
            }
        }
        return null;
    }

    // ---- sign colours ----------------------------------------------------------------------------------------

    /**
     * How the sign's lines should look to players right now. Called whenever the sign is about to be sent to
     * somebody, and remembered so that a later change can be sent too.
     */
    public SignLines showing(SignBlockEntity blockEntity) {
        ChunkEntries entries = entriesAt(blockEntity.getBlockPos());
        SignEntry sign = entries == null ? null : entries.signs.get(blockEntity.getBlockPos());
        if (sign == null || sign.blockEntity != blockEntity) {
            return SignLines.PLAIN;
        }
        if (mustWait(sign)) {
            // A chunk full of signs nobody has read yet: they go out as written and get their colours in a moment.
            sign.shown = SignLines.PLAIN;
            signsToRestyle.add(sign);
        } else {
            sign.shown = linesOf(sign);
        }
        return sign.shown;
    }

    private boolean mustWait(SignEntry sign) {
        return signReadingLeft <= 0 && !sign.isRead();
    }

    private SignLines linesOf(SignEntry sign) {
        TallyConfig config = TallyConfig.get();
        if (!config.enabled || !config.signRules || !config.signColors || destinationOf(sign.blockEntity) == null) {
            return SignLines.PLAIN;
        }
        ChestRule<Item> rule = ruleOf(sign);
        return rule.isRule() ? new SignLines(rule.statuses()) : SignLines.PLAIN;
    }

    private void restyleSigns() {
        Queue<SignEntry> batch = new ArrayDeque<>();
        for (SignEntry sign : signsToRestyle) {
            if (batch.size() == SIGNS_RESTYLED_PER_TICK) {
                break;
            }
            batch.add(sign);
        }
        for (SignEntry sign : batch) {
            if (mustWait(sign)) {
                return;
            }
            signsToRestyle.remove(sign);
            if (sign.shown != null && !sign.shown.equals(linesOf(sign))) {
                BlockState state = sign.blockEntity.getBlockState();
                level.sendBlockUpdated(sign.pos, state, state, 2);
            }
        }
    }

    private void restyleSignsOn(StorageCell cell) {
        signsToRestyle.addAll(signsByBlock.getOrDefault(cell.pos, Set.of()));
        if (cell.otherHalf() != null) {
            signsToRestyle.addAll(signsByBlock.getOrDefault(cell.otherHalf(), Set.of()));
        }
    }

    /** Signs and chests next to a chunk that just loaded may only now be known completely. */
    private void restyleSignsAlongBorder(ChunkPos pos) {
        // Diagonals too: a chest in a chunk's corner waits for this chunk, and its sign may be in the chunk beside it.
        for (int x = pos.x() - 1; x <= pos.x() + 1; x++) {
            for (int z = pos.z() - 1; z <= pos.z() + 1; z++) {
                ChunkEntries neighbour = chunks.get(ChunkPos.pack(x, z));
                if (neighbour != null) {
                    signsToRestyle.addAll(neighbour.signs.values());
                }
            }
        }
    }

    // ---- statistics ------------------------------------------------------------------------------------------

    /** Numbers for {@code /tally info}. */
    public record Statistics(int chunks, int containers, int signs, int claims, long plans, long refreshes) {
    }

    public Statistics statistics() {
        int containers = 0;
        int signs = 0;
        for (ChunkEntries entries : chunks.values()) {
            containers += entries.cells.size();
            signs += entries.signs.size();
        }
        return new Statistics(chunks.size(), containers, signs, claims.size(), totalPlans, totalRefreshes);
    }
}
