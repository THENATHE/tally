package com.thenathe.tally.gametest;

import com.thenathe.tally.Tally;
import com.thenathe.tally.config.TallyConfig;
import com.thenathe.tally.storage.Storage;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.FilteredText;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.WallHangingSignBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.Vec3;

/** Rule signs: where they count, how the index follows them, their colours and the action bar line. */
public class SignGameTests {
    private static boolean accepts(Yard yard, BlockPos chest, Item item) {
        Storage storage = yard.index().at(chest);
        return storage != null && storage.match(item) != null;
    }

    private static void edit(SignBlockEntity sign, ServerPlayer player, SignTextSlot side, String... lines) {
        sign.setAllowedPlayerEditor(player.getUUID());
        sign.updateSignText(player, side, List.of(lines).stream().map(FilteredText::passThrough).toList());
    }

    /** The sign's front as a client is sent it. */
    private static SignText sent(Yard yard, SignBlockEntity sign) {
        CompoundTag tag = sign.getUpdateTag(yard.level.registryAccess());
        return SignText.CODEC.parse(yard.level.registryAccess().createSerializationContext(NbtOps.INSTANCE), tag.get("front_text")).getOrThrow();
    }

    private static TextColor sentColor(Yard yard, SignBlockEntity sign, int line) {
        return sent(yard, sign).getMessages(false).get(line).getStyle().getColor();
    }

    /** {@code assertValueEqual} would crash the server on a missing colour instead of failing the test. */
    private static void assertColor(GameTestHelper helper, TextColor actual, TextColor expected, String what) {
        helper.assertTrue(expected.equals(actual), what + ": expected " + expected + ", got " + actual);
    }

    @GameTest(environment = "tally:sign_edit")
    public void editingASignUpdatesTheIndexAndTellsThePlayer(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        BlockPos chest = yard.chest(5, 0, 5);
        SignBlockEntity sign = yard.sign(chest);
        BlockPos copper = yard.copperChest(9, 0, 5);
        SignBlockEntity copperSign = yard.sign(copper);
        ServerPlayer player = TestPlayers.join(helper, "Writer", Vec3.atBottomCenterOf(yard.at(5, 0, 8)));
        try {
            helper.assertTrue(yard.index().at(chest).rule() == null, "an empty sign is a rule");
            edit(sign, player, SignTextSlot.FRONT, "Spruce Logs", "", "blorp", "");
            helper.assertTrue(accepts(yard, chest, Items.SPRUCE_LOG), "logs aren't accepted");
            helper.assertFalse(accepts(yard, chest, Items.SPRUCE_PLANKS), "planks are accepted");
            helper.assertValueEqual(TestPlayers.overlayLines(player),
                    List.of("Golems sort here: Spruce Log, Stripped Spruce Log; not understood: \"blorp\""), "action bar");

            edit(sign, player, SignTextSlot.BACK, "Spruce Planks", "", "", "");
            helper.assertTrue(accepts(yard, chest, Items.SPRUCE_PLANKS), "the back doesn't count");
            TestPlayers.overlayLines(player);
            sign.setWaxed(true);
            helper.assertTrue(accepts(yard, chest, Items.SPRUCE_LOG), "waxing the sign lost the rule");
            sign.setWaxed(false);

            edit(sign, player, SignTextSlot.BACK, "", "", "", "");
            edit(sign, player, SignTextSlot.FRONT, "Alex's chest", "", "", "");
            helper.assertTrue(yard.index().at(chest).rule() == null, "a plain label is a rule");
            helper.assertValueEqual(TestPlayers.overlayLines(player).getLast(),
                    "No sorting rule: golems don't know \"Alex's chest\"", "action bar");

            edit(copperSign, player, SignTextSlot.FRONT, "Spruce", "", "", "");
            helper.assertValueEqual(TestPlayers.overlayLines(player), List.of(), "action bar for a sign on a copper chest");

            edit(sign, player, SignTextSlot.FRONT, "Dirt", "", "", "");
            helper.assertTrue(accepts(yard, chest, Items.DIRT), "dirt isn't accepted");
            yard.level.removeBlock(sign.getBlockPos(), false);
            helper.assertTrue(yard.index().at(chest).rule() == null, "the rule outlived its sign");
            helper.succeed();
        } finally {
            TestPlayers.leave(player);
        }
    }

    @GameTest(environment = "tally:dump_sign")
    public void aDumpSignIsExplainedAndColored(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        BlockPos chest = yard.chest(5, 0, 5);
        SignBlockEntity sign = yard.sign(chest);
        ServerPlayer player = TestPlayers.join(helper, "Dumper", Vec3.atBottomCenterOf(yard.at(5, 0, 8)));
        try {
            edit(sign, player, SignTextSlot.FRONT, "#Dump", "Sand", "", "");
            helper.assertValueEqual(TestPlayers.overlayLines(player).getLast(),
                    "Golems sort here: Sand, Red Sand, Soul Sand +1 more, and whatever no other chest has or asks for", "action bar");
            edit(sign, player, SignTextSlot.FRONT, "#Dump", "", "", "");
            helper.assertValueEqual(TestPlayers.overlayLines(player), List.of("Golems sort here: whatever no other chest has or asks for"), "action bar");
            assertColor(helper, sentColor(yard, sign, 0), TallyConfig.color(TallyConfig.get().workingColor), "colour of the dump line");
            helper.succeed();
        } finally {
            TestPlayers.leave(player);
        }
    }

    @GameTest(environment = "tally:sign_label_beside")
    public void aLabelBesideARuleSignIsLeftOut(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        BlockPos chest = yard.chest(5, 0, 5);
        yard.sign(chest, Direction.EAST, "Alex's chest");
        yard.sign(chest, Direction.SOUTH, "-dirt");
        helper.assertTrue(accepts(yard, chest, Items.STONE), "the label turned the exclusion into nothing");
        helper.assertFalse(accepts(yard, chest, Items.DIRT), "dirt is accepted");
        helper.succeed();
    }

    @GameTest(environment = "tally:sign_places")
    public void everyKindOfSignCounts(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        BlockPos left = yard.at(4, 0, 4);
        BlockPos right = yard.at(5, 0, 4);
        yard.chest(5, 0, 4);
        yard.level.setBlockAndUpdate(left, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH).setValue(ChestBlock.TYPE, ChestType.LEFT));
        yard.level.setBlockAndUpdate(right, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH).setValue(ChestBlock.TYPE, ChestType.RIGHT));
        helper.assertValueEqual(yard.index().at(left).blocks().size(), 2, "halves of the double chest");
        helper.assertValueEqual(yard.index().at(left).emptySlots(), 54, "slots of the double chest");
        yard.sign(left, Direction.WEST, "Dirt");
        yard.sign(right, Direction.SOUTH, "Sand");
        for (BlockPos half : List.of(left, right)) {
            helper.assertTrue(accepts(yard, half, Items.DIRT) && accepts(yard, half, Items.SAND), "both signs count for " + half);
        }

        BlockPos standing = right.above();
        yard.level.setBlockAndUpdate(standing, Blocks.SPRUCE_SIGN.defaultBlockState());
        Yard.write((SignBlockEntity) yard.level.getBlockEntity(standing), SignTextSlot.FRONT, "Gravel");
        helper.assertTrue(accepts(yard, left, Items.GRAVEL), "a sign on top doesn't count");

        BlockPos high = yard.chest(9, 3, 9);
        yard.level.setBlockAndUpdate(high.below(), Blocks.CRIMSON_HANGING_SIGN.defaultBlockState());
        Yard.write((SignBlockEntity) yard.level.getBlockEntity(high.below()), SignTextSlot.BACK, "Flint");
        helper.assertTrue(accepts(yard, high, Items.FLINT), "a sign hanging below doesn't count");

        BlockPos barrel = yard.container(Blocks.BARREL, 9, 0, 4);
        yard.level.setBlockAndUpdate(barrel.east(), Blocks.WARPED_WALL_HANGING_SIGN.defaultBlockState().setValue(WallHangingSignBlock.FACING, Direction.NORTH));
        Yard.write((SignBlockEntity) yard.level.getBlockEntity(barrel.east()), SignTextSlot.FRONT, "Clay");
        helper.assertTrue(accepts(yard, barrel, Items.CLAY), "a hanging sign on the side doesn't count");

        yard.level.removeBlock(right, false);
        helper.assertValueEqual(yard.index().at(left).blocks().size(), 1, "halves left after breaking one");
        helper.assertFalse(accepts(yard, left, Items.SAND), "the broken half's sign still counts");
        helper.succeed();
    }

    @GameTest(environment = "tally:sign_colors")
    public void rulesInEffectAreColoredOnlyInWhatIsSent(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        TextColor working = TallyConfig.color(TallyConfig.get().workingColor);
        TextColor notUnderstood = TallyConfig.color(TallyConfig.get().notUnderstoodColor);
        BlockPos chest = yard.chest(5, 0, 5);
        SignBlockEntity sign = yard.sign(chest, "Spruce Logs", "blorp");
        sign.setText(sign.getText(SignTextSlot.FRONT).withColor(DyeColor.BLUE).withGlowingText(true), SignTextSlot.FRONT);

        assertColor(helper, sentColor(yard, sign, 0), working, "colour of the understood line");
        assertColor(helper, sentColor(yard, sign, 1), notUnderstood, "colour of the other line");
        helper.assertTrue(sentColor(yard, sign, 2) == null, "a blank line is coloured");
        helper.assertValueEqual(sent(yard, sign).getColor(), DyeColor.BLUE, "dye in what is sent");
        helper.assertTrue(sent(yard, sign).hasGlowingText(), "the glow is lost");
        helper.assertValueEqual(sent(yard, sign).getMessages(false).getFirst().getString(), "Spruce Logs", "text in what is sent");
        helper.assertTrue(sign.getText(SignTextSlot.FRONT).getMessages(false).getFirst().getStyle().isEmpty(), "the stored sign was styled");

        BlockPos onSpruce = yard.chest(3, 0, 5);
        yard.level.setBlockAndUpdate(onSpruce.south(), Blocks.SPRUCE_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, Direction.SOUTH));
        SignBlockEntity darkSign = (SignBlockEntity) yard.level.getBlockEntity(onSpruce.south());
        Yard.write(darkSign, SignTextSlot.FRONT, "Dirt");
        assertColor(helper, sentColor(yard, darkSign, 0), TallyConfig.color(TallyConfig.get().workingColorOnDarkWood), "colour on dark wood");

        SignBlockEntity label = yard.sign(yard.chest(8, 0, 5), "Alex's chest");
        helper.assertTrue(sentColor(yard, label, 0) == null, "a plain label is coloured");
        SignBlockEntity onCopper = yard.sign(yard.copperChest(10, 0, 5), "Spruce");
        helper.assertTrue(sentColor(yard, onCopper, 0) == null, "a sign on a copper chest is coloured");

        TallyConfig config = TallyConfig.get();
        config.signColors = false;
        Yard.use(helper, config);
        helper.assertTrue(sentColor(yard, sign, 0) == null, "colours stay after switching them off");
        config.signColors = true;
        config.workingColor = "#123456";
        Yard.use(helper, config);
        assertColor(helper, sentColor(yard, sign, 0), TextColor.parseColor("#123456").getOrThrow(), "the configured colour");

        yard.level.removeBlock(chest, false);
        yard.level.setBlockAndUpdate(chest, Blocks.STONE.defaultBlockState());
        helper.assertTrue(yard.level.getBlockEntity(sign.getBlockPos()) != sign || sentColor(yard, sign, 0) == null, "a sign on stone is coloured");
        helper.succeed();
    }

    @GameTest(environment = "tally:sign_colors_follow", maxTicks = 200)
    public void playersAreSentNewColorsWhenAChestComesOrGoes(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        BlockPos post = yard.at(5, 0, 5);
        yard.level.setBlockAndUpdate(post, Blocks.STONE.defaultBlockState());
        SignBlockEntity sign = yard.sign(post, "Spruce");
        TextColor working = TallyConfig.color(TallyConfig.get().workingColor);
        ServerPlayer player = TestPlayers.join(helper, "Watcher", Vec3.atBottomCenterOf(yard.at(5, 0, 8)));
        TextColor[] lastSent = new TextColor[1];
        helper.onEachTick(() -> {
            for (Object packet : TestPlayers.packets(player)) {
                if (packet instanceof ClientboundBlockEntityDataPacket data && data.getPos().equals(sign.getBlockPos())) {
                    lastSent[0] = SignText.CODEC.parse(yard.level.registryAccess().createSerializationContext(NbtOps.INSTANCE),
                            data.getTag().get("front_text")).getOrThrow().getMessages(false).getFirst().getStyle().getColor();
                }
            }
        });
        helper.startSequence()
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(lastSent[0] == null, "a sign on stone is coloured");
                    yard.level.setBlock(post, Blocks.CHEST.defaultBlockState(), 2 | 16);
                })
                .thenWaitUntil(() -> helper.assertTrue(working.equals(lastSent[0]), "no colour was sent once there is a chest"))
                .thenExecute(() -> {
                    TallyConfig config = TallyConfig.get();
                    config.workingColor = "#123456";
                    Yard.use(helper, config);
                })
                .thenWaitUntil(() -> helper.assertTrue(TallyConfig.color("#123456").equals(lastSent[0]), "a new colour in the settings wasn't sent"))
                .thenExecute(() -> yard.level.setBlock(post, Blocks.STONE.defaultBlockState(), 2 | 16))
                .thenWaitUntil(() -> helper.assertTrue(lastSent[0] == null, "the colour stays without a chest"))
                .thenExecute(() -> TestPlayers.leave(player))
                .thenSucceed();
    }

    @GameTest(environment = "tally:sign_reedit")
    public void repeatedEditsKeepTheTextClean(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        BlockPos chest = yard.chest(5, 0, 5);
        SignBlockEntity sign = yard.sign(chest);
        ServerPlayer player = TestPlayers.join(helper, "Editor", Vec3.atBottomCenterOf(yard.at(5, 0, 8)));
        try {
            edit(sign, player, SignTextSlot.FRONT, "Spruce", "-leaves", "blorp", "");
            for (int round = 0; round < 5; round++) {
                // A client edits the coloured text it was sent and returns plain strings.
                String[] shown = sent(yard, sign).getMessages(false).stream().map(line -> line.getString()).toArray(String[]::new);
                edit(sign, player, SignTextSlot.FRONT, shown);
            }
            List<String> stored = sign.getText(SignTextSlot.FRONT).getMessages(false).stream().map(line -> line.getString()).toList();
            helper.assertValueEqual(stored, List.of("Spruce", "-leaves", "blorp", ""), "text after five edits");
            helper.assertTrue(sign.getText(SignTextSlot.FRONT).getMessages(false).stream().allMatch(line -> line.getStyle().isEmpty()), "styles got into the sign");
            helper.assertTrue(accepts(yard, chest, Items.SPRUCE_STAIRS) && !accepts(yard, chest, Items.SPRUCE_LEAVES), "the rule changed");
            helper.succeed();
        } finally {
            TestPlayers.leave(player);
        }
    }

    @GameTest(environment = "tally:aliases")
    public void everyDefaultAliasRuleMatchesSomething(GameTestHelper helper) {
        Yard.open(helper);
        for (Map.Entry<String, List<String>> alias : TallyConfig.get().aliases.entrySet()) {
            helper.assertTrue(Tally.rules().rule(List.of(alias.getKey())).isRule(), "alias " + alias.getKey() + " matches nothing");
            for (String rule : alias.getValue()) {
                String positive = rule.startsWith("-") ? rule.substring(1) : rule;
                helper.assertFalse(Tally.rules().compiler().matches(positive).isEmpty(), "alias " + alias.getKey() + " has a dead rule: " + rule);
            }
        }
        for (var expected : Map.of("food", Items.BREAD, "tools", Items.IRON_PICKAXE, "weapons", Items.IRON_SWORD, "armour", Items.IRON_CHESTPLATE,
                "ores", Items.IRON_ORE, "seeds", Items.WHEAT_SEEDS, "wood", Items.OAK_PLANKS, "redstone", Items.REPEATER).entrySet()) {
            helper.assertTrue(Tally.rules().rule(List.of(expected.getKey())).specificityOf(expected.getValue()) != null,
                    expected.getKey() + " leaves out " + BuiltInRegistries.ITEM.getKey(expected.getValue()));
        }
        helper.assertTrue(Tally.rules().rule(List.of("tools")).specificityOf(Items.IRON_SWORD) == null, "swords count as tools");
        helper.succeed();
    }
}
