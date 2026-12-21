package com.thenathe.tally.gametest;

import com.thenathe.tally.Tally;
import com.thenathe.tally.config.TallyConfig;
import com.thenathe.tally.storage.Storage;
import com.thenathe.tally.storage.StorageIndex;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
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
        yard.keepTicking();
        yard.clear();
        yard.build();
        helper.onEachTick(yard::watchLids);
        return yard;
    }

    static void use(GameTestHelper helper, TallyConfig config) {
        TallyConfig.use(config);
        Tally.rulesChanged(helper.getLevel().getServer());
    }

    /**
     * The yard is larger than the test's own plot, whose place is random. Without this a golem that crosses into
     * the wrong chunk stands still until the test times out. The test runner lets go of the chunks itself.
     */
    private void keepTicking() {
        ChunkPos.rangeClosed(ChunkPos.containing(corner), ChunkPos.containing(corner.offset(SIZE + 1, 0, SIZE + 1)))
                .forEach(chunk -> level.setChunkForced(chunk.x(), chunk.z(), true));
    }

    private void clear() {
        level.getEntitiesOfClass(CopperGolem.class, inside().inflate(16)).forEach(Entity::discard);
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

    private void watchLids() {
        for (BlockPos pos : containers) {
            Container container = Storage.containerAt(level, pos);
            boolean open = container != null && !container.getEntitiesWithContainerOpen().isEmpty();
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
        int total = 0;
        for (BlockPos pos : containers) {
            total += count(pos, item);
        }
        for (CopperGolem golem : level.getEntitiesOfClass(CopperGolem.class, inside())) {
            total += golem.getMainHandItem().is(item) ? golem.getMainHandItem().getCount() : 0;
        }
        for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, inside())) {
            total += entity.getItem().is(item) ? entity.getItem().getCount() : 0;
        }
        return total;
    }
}
