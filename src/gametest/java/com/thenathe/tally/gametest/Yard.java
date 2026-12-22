package com.thenathe.tally.gametest;

import com.thenathe.tally.Tally;
import com.thenathe.tally.config.TallyConfig;
import com.thenathe.tally.storage.Storage;
import com.thenathe.tally.storage.StorageIndex;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * A walled yard to sort in, the only place with chests or golems while its test runs. Counts every time a lid opens,
 * and every item inside the walls.
 */
final class Yard {
    static final int SIZE = 12;
    private static final int HEIGHT = 8;
    private static Yard previous;

    final ServerLevel level;
    private final BlockPos corner;
    private final Set<BlockPos> containers = new LinkedHashSet<>();
    private final Set<BlockPos> openNow = new LinkedHashSet<>();
    private final List<UUID> golems = new ArrayList<>();
    /** The block of every chest that opened, in order. */
    final List<BlockPos> openings = new ArrayList<>();

    private Yard(GameTestHelper helper) {
        this.level = helper.getLevel();
        this.corner = helper.absolutePos(BlockPos.ZERO);
    }

    static Yard open(GameTestHelper helper) {
        if (previous != null) {
            previous.clear();
        }
        TallyConfig config = new TallyConfig();
        config.settleTicks = 5;
        config.searchRadius = SIZE;
        use(helper, config);
        Yard yard = new Yard(helper);
        previous = yard;
        yard.loadChunks();
        helper.onEachTick(yard::keepTicking);
        yard.clear();
        yard.build();
        helper.onEachTick(() -> yard.watchLids(helper));
        return yard;
    }

    static void use(GameTestHelper helper, TallyConfig config) {
        TallyConfig.use(config);
        Tally.rulesChanged(helper.getLevel().getServer());
    }

    /**
     * The yard is larger than the test's own plot, whose place is random, and a golem that crosses into a chunk that
     * isn't ticking stands still. The test server runs through a thousand ticks in less time than new chunks take, so
     * it waits for them here. Not forced chunks: the test runner lets go of all of those whenever any test ends.
     */
    private void loadChunks() {
        CompletableFuture<?> loaded = CompletableFuture.allOf(chunks()
                .map(chunk -> level.getChunkSource().addTicketAndLoadWithRadius(TicketType.PORTAL, chunk, 3))
                .toArray(CompletableFuture[]::new));
        level.getServer().managedBlock(loaded::isDone);
    }

    /** A portal's ticket runs out by itself some time after the test. */
    private void keepTicking() {
        chunks().forEach(chunk -> level.getChunkSource().addTicketWithRadius(TicketType.PORTAL, chunk, 3));
    }

    private Stream<ChunkPos> chunks() {
        return ChunkPos.rangeClosed(ChunkPos.containing(corner), ChunkPos.containing(corner.offset(SIZE + 1, 0, SIZE + 1)));
    }

    private void clear() {
        level.getEntitiesOfClass(CopperGolem.class, inside().inflate(16)).forEach(Entity::discard);
        golems.forEach(golem -> index().claims().release(golem));
        for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(SIZE + 1, HEIGHT, SIZE + 1))) {
            if (level.getBlockEntity(pos) instanceof Container container) {
                container.clearContent();
            }
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        level.getEntitiesOfClass(ItemEntity.class, inside().inflate(16)).forEach(Entity::discard);
    }

    private void build() {
        for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(SIZE + 1, HEIGHT, SIZE + 1))) {
            int x = pos.getX() - corner.getX();
            int z = pos.getZ() - corner.getZ();
            boolean wall = x == 0 || z == 0 || x == SIZE + 1 || z == SIZE + 1;
            if (pos.getY() == corner.getY()) {
                level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            } else if (wall) {
                level.setBlock(pos, Blocks.BARRIER.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    private AABB inside() {
        return AABB.encapsulatingFullBlocks(corner, corner.offset(SIZE + 1, HEIGHT, SIZE + 1));
    }

    private void watchLids(GameTestHelper helper) {
        for (BlockPos pos : containers) {
            Container container = Storage.containerAt(level, pos);
            int openedBy = container == null ? 0 : container.getEntitiesWithContainerOpen().size();
            helper.assertTrue(openedBy <= 1, "two golems share a lid instead of taking turns");
            boolean open = openedBy > 0;
            if (open && openNow.add(pos)) {
                openings.add(pos);
            } else if (!open) {
                openNow.remove(pos);
            }
        }
    }

    // ---- building --------------------------------------------------------------------------------------------

    /** A block inside the walls: {@code x} and {@code z} from 1 to {@link #SIZE}, {@code y} from 0 on the floor. */
    BlockPos at(int x, int y, int z) {
        return corner.offset(x, y + 1, z);
    }

    /** A chest or barrel with its front to the south, holding these stacks. */
    BlockPos container(Block block, int x, int y, int z, ItemStack... stacks) {
        BlockPos pos = at(x, y, z);
        BlockState state = block.defaultBlockState();
        if (block instanceof ChestBlock) {
            state = state.setValue(ChestBlock.FACING, Direction.SOUTH);
        }
        level.setBlockAndUpdate(pos, state);
        Container container = (Container) level.getBlockEntity(pos);
        for (int slot = 0; slot < stacks.length; slot++) {
            container.setItem(slot, stacks[slot]);
        }
        containers.add(pos);
        return pos;
    }

    BlockPos chest(int x, int y, int z, ItemStack... stacks) {
        return container(Blocks.CHEST, x, y, z, stacks);
    }

    BlockPos copperChest(int x, int y, int z, ItemStack... stacks) {
        return container(Blocks.COPPER_CHEST.weathering().unaffected(), x, y, z, stacks);
    }

    /** A wall sign on the south side of a chest. */
    SignBlockEntity sign(BlockPos chest, String... lines) {
        return sign(chest, Direction.SOUTH, lines);
    }

    SignBlockEntity sign(BlockPos chest, Direction side, String... lines) {
        BlockPos pos = chest.relative(side);
        level.setBlockAndUpdate(pos, Blocks.OAK_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, side));
        SignBlockEntity sign = (SignBlockEntity) level.getBlockEntity(pos);
        write(sign, SignTextSlot.FRONT, lines);
        return sign;
    }

    static void write(SignBlockEntity sign, SignTextSlot side, String... lines) {
        SignText.Mutable text = SignText.EMPTY.asMutable();
        for (int line = 0; line < lines.length; line++) {
            text.setLine(line, Component.literal(lines[line]));
        }
        sign.setText(text.asImmutable(), side);
    }

    CopperGolem golem(int x, int z) {
        CopperGolem golem = EntityTypes.COPPER_GOLEM.create(level, EntitySpawnReason.COMMAND);
        BlockPos pos = at(x, 0, z);
        golem.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        level.addFreshEntity(golem);
        golems.add(golem.getUUID());
        return golem;
    }

    // ---- counting --------------------------------------------------------------------------------------------

    StorageIndex index() {
        return Tally.index(level);
    }

    Container open(BlockPos pos) {
        return (Container) level.getBlockEntity(pos);
    }

    int count(BlockPos pos, Item item) {
        return level.getBlockEntity(pos) instanceof Container container ? container.countItem(item) : 0;
    }

    /** Everything of one kind inside the walls: in chests, in golems' hands and lying around. */
    int total(Item item) {
        return total(stack -> stack.is(item));
    }

    int totalOfAll() {
        return total(stack -> true);
    }

    private int total(Predicate<ItemStack> counted) {
        List<ItemStack> stacks = new ArrayList<>();
        for (BlockPos pos : containers) {
            if (level.getBlockEntity(pos) instanceof Container container) {
                container.forEach(stacks::add);
            }
        }
        level.getEntitiesOfClass(CopperGolem.class, inside()).forEach(golem -> stacks.add(golem.getMainHandItem()));
        level.getEntitiesOfClass(ItemEntity.class, inside()).forEach(entity -> stacks.add(entity.getItem()));
        return stacks.stream().filter(counted).mapToInt(ItemStack::getCount).sum();
    }
}
