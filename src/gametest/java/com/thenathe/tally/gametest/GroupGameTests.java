package com.thenathe.tally.gametest;

import com.thenathe.tally.Tally;
import com.thenathe.tally.config.TallyConfig;
import com.thenathe.tally.rules.ChestRule;
import com.thenathe.tally.rules.RuleCompiler;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.phys.Vec3;

/** Signs with the built-in groups, on a server with its real tags. */
public class GroupGameTests {
    @GameTest(environment = "tally:group_spruce", maxTicks = 5000)
    public void whatIsMadeOfSpruceGoesToTheSpruceChest(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        BlockPos source = yard.copperChest(6, 0, 10, new ItemStack(Items.SPRUCE_STAIRS, 10), new ItemStack(Items.SPRUCE_BOAT),
                new ItemStack(Items.SPRUCE_SIGN, 5), new ItemStack(Items.SPRUCE_LOG, 64), new ItemStack(Items.SPRUCE_PLANKS, 30),
                new ItemStack(Items.SPRUCE_LEAVES, 12), new ItemStack(Items.OAK_PLANKS, 7));
        BlockPos everythingElse = yard.chest(3, 0, 2);
        BlockPos planks = yard.chest(6, 0, 2);
        BlockPos logs = yard.chest(9, 0, 2);
        yard.sign(everythingElse, "#spruce");
        yard.sign(planks, "Spruce Planks");
        yard.sign(logs, "Spruce Logs");
        yard.golem(5, 6);
        yard.golem(7, 6);
        helper.succeedWhen(() -> {
            helper.assertValueEqual(yard.count(everythingElse, Items.SPRUCE_STAIRS), 10, "stairs in the spruce chest");
            helper.assertValueEqual(yard.count(everythingElse, Items.SPRUCE_BOAT), 1, "boats in the spruce chest");
            helper.assertValueEqual(yard.count(everythingElse, Items.SPRUCE_SIGN), 5, "signs in the spruce chest");
            helper.assertValueEqual(yard.count(logs, Items.SPRUCE_LOG), 64, "logs in the log chest");
            helper.assertValueEqual(yard.count(planks, Items.SPRUCE_PLANKS), 30, "planks in the plank chest");
            helper.assertValueEqual(yard.count(source, Items.SPRUCE_LEAVES), 12, "leaves left alone");
            helper.assertValueEqual(yard.count(source, Items.OAK_PLANKS), 7, "oak planks left alone");
            helper.assertValueEqual(yard.openings.size(), 10, "lids opened: one there and one back per kind of item");
        });
    }

    @GameTest(environment = "tally:group_kinds", maxTicks = 5000)
    public void colorsAndKindsOfBlockHaveChestsToo(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        Item redWool = Items.WOOL.pick(DyeColor.RED);
        Item redGlass = Items.STAINED_GLASS.pick(DyeColor.RED);
        Item blueGlass = Items.STAINED_GLASS.pick(DyeColor.BLUE);
        Item blueWool = Items.WOOL.pick(DyeColor.BLUE);
        BlockPos source = yard.copperChest(6, 0, 10, new ItemStack(redWool, 20), new ItemStack(redGlass, 9), new ItemStack(blueGlass, 8),
                new ItemStack(blueWool, 4), new ItemStack(Items.RED_SANDSTONE, 6));
        BlockPos red = yard.chest(4, 0, 2);
        BlockPos glass = yard.chest(8, 0, 2);
        yard.sign(red, "#red");
        yard.sign(glass, "#glass");
        yard.golem(5, 6);
        helper.succeedWhen(() -> {
            helper.assertValueEqual(yard.count(red, redWool), 20, "red wool in the red chest");
            helper.assertValueEqual(yard.count(red, redGlass), 9, "red glass, as fewer items are red than glass");
            helper.assertValueEqual(yard.count(glass, blueGlass), 8, "blue glass in the glass chest");
            helper.assertValueEqual(yard.count(source, blueWool), 4, "blue wool left alone");
            helper.assertValueEqual(yard.count(source, Items.RED_SANDSTONE), 6, "red sandstone left alone");
        });
    }

    @GameTest(environment = "tally:group_metal", maxTicks = 5000)
    public void ironWithoutArmor(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        BlockPos source = yard.copperChest(6, 0, 10, new ItemStack(Items.IRON_PICKAXE), new ItemStack(Items.IRON_INGOT, 30),
                new ItemStack(Items.IRON_CHESTPLATE), new ItemStack(Items.IRON_HORSE_ARMOR), new ItemStack(Items.GOLD_INGOT, 3));
        BlockPos iron = yard.chest(6, 0, 2);
        yard.sign(iron, "#iron -#armor");
        yard.golem(5, 6);
        helper.succeedWhen(() -> {
            helper.assertValueEqual(yard.count(iron, Items.IRON_PICKAXE), 1, "pickaxes in the iron chest");
            helper.assertValueEqual(yard.count(iron, Items.IRON_INGOT), 30, "ingots in the iron chest");
            helper.assertValueEqual(yard.count(source, Items.IRON_CHESTPLATE), 1, "chestplates left alone");
            helper.assertValueEqual(yard.count(source, Items.IRON_HORSE_ARMOR), 1, "horse armor left alone");
            helper.assertValueEqual(yard.count(source, Items.GOLD_INGOT), 3, "gold left alone");
        });
    }

    @GameTest(environment = "tally:group_farm", maxTicks = 5000)
    public void aFarmHasItsOwnChest(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        yard.copperChest(6, 0, 10, new ItemStack(Items.IRON_INGOT, 64), new ItemStack(Items.POPPY, 12), new ItemStack(Items.IRON_BLOCK, 9),
                new ItemStack(Items.IRON_NUGGET, 5));
        BlockPos iron = yard.chest(6, 0, 4);
        BlockPos farm = yard.chest(6, 0, 1);
        yard.sign(iron, "#iron");
        yard.sign(farm, "#iron_farm");
        yard.golem(5, 7);
        helper.succeedWhen(() -> {
            helper.assertValueEqual(yard.count(farm, Items.IRON_INGOT), 64, "ingots in the farm's chest, though the iron chest is nearer");
            helper.assertValueEqual(yard.count(farm, Items.POPPY), 12, "poppies in the farm's chest");
            helper.assertValueEqual(yard.count(farm, Items.IRON_BLOCK), 9, "iron blocks in the farm's chest");
            helper.assertValueEqual(yard.count(iron, Items.IRON_NUGGET), 5, "nuggets in the iron chest");
        });
    }

    @GameTest(environment = "tally:group_lines", maxTicks = 5000)
    public void aRuleOnSeveralLinesIsTheSameRule(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        BlockPos source = yard.copperChest(6, 0, 10, new ItemStack(Items.IRON_SWORD), new ItemStack(Items.IRON_HELMET),
                new ItemStack(Items.WOOL.pick(DyeColor.LIGHT_BLUE), 8), new ItemStack(Items.WOOL.pick(DyeColor.BLUE), 4), new ItemStack(Items.POPPY, 2));
        BlockPos oneLine = yard.chest(4, 0, 2);
        BlockPos manyLines = yard.chest(8, 0, 2);
        yard.sign(oneLine, "#iron, -#armor, #light_blue_wool, poppy");
        SignBlockEntity sign = yard.sign(manyLines, "#iron", "-#armor", "#light_blue_", "wool");
        Yard.write(sign, SignTextSlot.BACK, "poppy");
        yard.golem(5, 6);
        helper.succeedWhen(() -> {
            ChestRule<Item> expected = yard.index().at(oneLine).rule();
            helper.assertValueEqual(yard.index().at(manyLines).rule().accepted(), expected.accepted(), "what the two chests accept");
            helper.assertValueEqual(expected.accepted().size(), 19, "kinds of items accepted");
            helper.assertTrue(yard.count(oneLine, Items.IRON_SWORD) + yard.count(manyLines, Items.IRON_SWORD) == 1, "the sword isn't sorted");
            Item lightBlue = Items.WOOL.pick(DyeColor.LIGHT_BLUE);
            helper.assertValueEqual(yard.count(oneLine, lightBlue) + yard.count(manyLines, lightBlue), 8, "light blue wool sorted");
            helper.assertValueEqual(yard.count(oneLine, Items.POPPY) + yard.count(manyLines, Items.POPPY), 2, "poppies sorted");
            helper.assertValueEqual(yard.count(source, Items.IRON_HELMET), 1, "helmets left alone");
            helper.assertValueEqual(yard.count(source, Items.WOOL.pick(DyeColor.BLUE)), 4, "blue wool left alone");
        });
    }

    @GameTest(environment = "tally:group_namespace", maxTicks = 5000)
    public void aNamespaceNamesTheGamesOwnTagsAndItems(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        BlockPos source = yard.copperChest(6, 0, 10, new ItemStack(Items.SPRUCE_PLANKS, 20), new ItemStack(Items.OAK_PLANKS, 5),
                new ItemStack(Items.STONE, 30), new ItemStack(Items.STONE_BRICKS, 6));
        BlockPos planks = yard.chest(4, 0, 2);
        BlockPos stone = yard.chest(8, 0, 2);
        yard.sign(planks, "#m:planks", "-m:oak_planks");
        yard.sign(stone, "minecraft:stone");
        yard.golem(5, 6);
        helper.succeedWhen(() -> {
            helper.assertValueEqual(yard.count(planks, Items.SPRUCE_PLANKS), 20, "spruce planks in the plank chest");
            helper.assertValueEqual(yard.count(stone, Items.STONE), 30, "stone in the stone chest");
            helper.assertValueEqual(yard.count(source, Items.OAK_PLANKS), 5, "oak planks left alone");
            helper.assertValueEqual(yard.count(source, Items.STONE_BRICKS), 6, "stone bricks left alone");
        });
    }

    @GameTest(environment = "tally:group_table")
    public void everyGroupHoldsSomethingAndTheOwnerCanChangeIt(GameTestHelper helper) {
        Yard.open(helper);
        RuleCompiler<Item> rules = Tally.rules().compiler();
        helper.assertValueEqual(rules.groupRulesNotUnderstood(), Map.of(), "rules that match nothing");
        helper.assertTrue(rules.groupNames().values().stream().mapToInt(List::size).sum() > 180, "groups are missing");
        helper.assertTrue(rules.matches("#food").contains(Items.BREAD) && !rules.matches("#food").contains(Items.COD_BUCKET), "food");

        TallyConfig settings = new TallyConfig();
        settings.aliases.put("spruce", new ArrayList<>(List.of("#spruce", "spruce leaves")));
        settings.aliases.put("glass", new ArrayList<>());
        Yard.use(helper, settings);
        rules = Tally.rules().compiler();
        helper.assertTrue(rules.matches("#spruce").contains(Items.SPRUCE_LEAVES) && rules.matches("#spruce").contains(Items.SPRUCE_DOOR), "the owner's leaves");
        helper.assertTrue(rules.matches("#glass").isEmpty(), "a group that is switched off");
        helper.succeed();
    }

    @GameTest(environment = "tally:group_command")
    public void theCommandListsGroups(GameTestHelper helper) {
        Yard yard = Yard.open(helper);
        ServerPlayer player = TestPlayers.join(helper, "Reader", Vec3.atBottomCenterOf(yard.at(5, 0, 7)));
        CommandSourceStack operator = player.createCommandSourceStack().withPermission(LevelBasedPermissionSet.GAMEMASTER);
        Commands commands = yard.level.getServer().getCommands();
        try {
            commands.performPrefixedCommand(operator, "tally groups");
            List<String> answer = TestPlayers.chatLines(player);
            helper.assertTrue(answer.stream().anyMatch(line -> line.contains("\nWood: oak, spruce, birch")), "no list in " + answer);
            helper.assertTrue(answer.stream().anyMatch(line -> line.contains("\nFarms, such as #iron_farm: iron, gold, mob")), "no farms in " + answer);
            commands.performPrefixedCommand(operator, "tally groups iron_tools");
            answer = TestPlayers.chatLines(player);
            helper.assertTrue(answer.stream().anyMatch(line -> line.startsWith("#iron_tools: 6 items: Iron ")), "no name made of two in " + answer);
            commands.performPrefixedCommand(operator, "tally groups m:copper");
            answer = TestPlayers.chatLines(player);
            helper.assertTrue(answer.stream().anyMatch(line -> line.startsWith("#minecraft:copper: 8 items: ")), "no tag by its short name in " + answer);
            commands.performPrefixedCommand(operator, "tally groups mud bricks");
            answer = TestPlayers.chatLines(player);
            helper.assertTrue(answer.contains("#mud bricks: everything made of mud bricks. 4 items: Mud Bricks, Mud Brick Slab, Mud Brick Wall, Mud Brick Stairs"),
                    "no contents in " + answer);
            commands.performPrefixedCommand(operator, "tally groups blorp");
            answer = TestPlayers.chatLines(player);
            helper.assertTrue(answer.contains("There is no group or item tag called blorp."), "no refusal in " + answer);
            helper.succeed();
        } finally {
            TestPlayers.leave(player);
        }
    }
}
