package com.thenathe.tally.storage;

import com.thenathe.tally.Tally;
import com.thenathe.tally.config.TallyConfig;
import com.thenathe.tally.rules.ChestRule;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;

/** When a sign is read again and when not. */
public class SignEntryGameTests {
    @GameTest(environment = "tally:sign_reading")
    public void aSignIsReadOnceUntilItsTextOrTheRulesChange(GameTestHelper helper) {
        TallyConfig.use(new TallyConfig());
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        helper.getLevel().setBlockAndUpdate(pos, Blocks.OAK_SIGN.defaultBlockState());
        SignBlockEntity block = (SignBlockEntity) helper.getLevel().getBlockEntity(pos);
        block.setText(SignText.EMPTY.asMutable().setLine(0, Component.literal("Sand")).asImmutable(), SignTextSlot.FRONT);
        SignEntry sign = new SignEntry(block);
        helper.assertFalse(sign.isRead(), "a new sign counts as read");
        ChestRule<Item> rule = sign.rule();
        helper.assertTrue(rule.specificityOf(Items.SAND) != null, "sand isn't asked for");
        // More different signs than the rule book remembers, as in a hall with that many of them.
        for (int other = 0; other < 1100; other++) {
            Tally.rules().rule(List.of("Sand", "label " + other));
        }
        helper.assertTrue(sign.rule() == rule, "the sign was read again although nothing changed");

        Tally.rulesChanged(helper.getLevel().getServer());
        helper.assertFalse(sign.isRead(), "the sign keeps its meaning after a reload");
        sign.rule();
        sign.textChanged();
        helper.assertFalse(sign.isRead(), "the sign keeps its meaning after an edit");
        helper.succeed();
    }
}
