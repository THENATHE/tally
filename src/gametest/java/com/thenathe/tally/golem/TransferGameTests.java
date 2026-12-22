package com.thenathe.tally.golem;

import com.thenathe.tally.storage.StackKey;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

/** The two methods in which items change place. */
public class TransferGameTests {
    /** Stands for a comparator, or a mod's hook, that fails when the chest's contents change for the second time. */
    private static final class FailingChest extends ChestBlockEntity {
        private int changesLeft = Integer.MAX_VALUE;

        FailingChest() {
            super(BlockPos.ZERO, Blocks.CHEST.defaultBlockState());
        }

        @Override
        public void setChanged() {
            if (--changesLeft == 0) {
                throw new IllegalStateException("on purpose");
            }
        }
    }

    private static void failing(GameTestHelper helper, Runnable transfer) {
        try {
            transfer.run();
        } catch (IllegalStateException expected) {
            return;
        }
        helper.fail("the chest didn't fail");
    }

    @GameTest
    public void aFailureMidwayNeitherLosesNorDoublesItems(GameTestHelper helper) {
        FailingChest chest = new FailingChest();
        for (int slot = 0; slot < 3; slot++) {
            chest.setItem(slot, new ItemStack(Items.DIRT, 20));
        }
        ItemStack[] hand = {ItemStack.EMPTY};
        chest.changesLeft = 2;
        failing(helper, () -> ContainerTransfers.take(chest, StackKey.of(new ItemStack(Items.DIRT)), 64, taken -> hand[0] = taken));
        helper.assertValueEqual(hand[0].getCount(), 40, "dirt in hand");
        helper.assertValueEqual(chest.countItem(Items.DIRT), 20, "dirt left in the chest");

        chest.changesLeft = Integer.MAX_VALUE;
        chest.setItem(1, new ItemStack(Items.DIRT, 50));
        chest.changesLeft = 2;
        failing(helper, () -> ContainerTransfers.put(chest, hand[0]));
        helper.assertValueEqual(chest.countItem(Items.DIRT) + hand[0].getCount(), 110, "dirt altogether");
        helper.succeed();
    }
}
