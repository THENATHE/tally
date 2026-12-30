package com.thenathe.tally.qa;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;

/**
 * Tally's client half in a real client. The scenario comes from -Dtally.qa.scenario:
 *
 * <ul>
 * <li>helper: on a server with Tally, writes a rule with the sign helper's suggestions, then looks at the cheat
 * sheet, the switch, and the finished sign.</li>
 * <li>plain: the same client on a server without Tally, where a sign must be edited as in vanilla.</li>
 * <li>ledger: on a server with Tally, writes a copper ledger and looks at what the helper makes of it.</li>
 * <li>single: a single-player world, where golems sort into a signed chest and one with a ledger, and the helper is
 * there too.</li>
 * </ul>
 */
public final class TallyQa implements FabricClientGameTest {
    private static final String ADDRESS = System.getProperty("tally.qa.address", "127.0.0.1:25594");
    // Beside the row of chests that qa/scene.txt builds.
    private static final BlockPos CHEST = new BlockPos(9, -60, 7);
    private static final BlockPos SIGN = CHEST.north();
    private static final String LEDGER = "minecraft:enchanted_book[custom_data={\"tally:ledger\":{}},item_name=\"Copper Ledger\","
            + "item_model=\"minecraft:knowledge_book\",enchantment_glint_override=false]";
    private static final int WORKING_COLOR = 0x005A10;
    private static final int NOT_UNDERSTOOD_COLOR = 0x9E0000;

    private Qa qa;
    private ClientGameTestContext context;

    @Override
    public void runTest(ClientGameTestContext context) {
        this.context = context;
        String scenario = System.getProperty("tally.qa.scenario", "helper");
        qa = new Qa(context, scenario);
        try {
            context.runOnClient(client -> client.options.pauseOnLostFocus = false);
            String[] window = System.getProperty("tally.qa.window", "854x480").split("x");
            context.getInput().resizeWindow(Integer.parseInt(window[0]), Integer.parseInt(window[1]));
            qa.check("Tally is on this client", FabricLoader.getInstance().isModLoaded("tally"), "");
            switch (scenario) {
                case "helper" -> helper();
                case "plain" -> plain();
                case "ledger" -> ledger();
                case "single" -> single();
                default -> throw new IllegalArgumentException("unknown scenario " + scenario);
            }
        } catch (Throwable throwable) {
            qa.check("scenario finished without an exception", false, throwable);
            throwable.printStackTrace();
        } finally {
            qa.note("chat", QaMessages.chat());
            qa.write();
            context.runOnClient(client -> {
                if (client.level != null) {
                    client.disconnect(new TitleScreen(), false);
                }
            });
            context.waitTicks(20);
        }
    }

    private void connect() {
        qa.section("joining");
        context.runOnClient(client -> {
            ServerData data = new ServerData("Tally QA", ADDRESS, ServerData.Type.OTHER);
            ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(ADDRESS), data, false, null);
        });
        context.waitFor(client -> client.player != null && client.level != null && client.gui.overlay() == null
                && client.gui.screen() == null, 20 * 180);
        context.waitTicks(40);
        qa.check("joined " + ADDRESS, true, context.computeOnClient(client -> client.player.getName().getString()));
    }

    /** An empty chest with a blank sign, and the player in front of it. */
    private void placeSignedChest(Consumer<String> commands) {
        commands.accept("gamemode creative @a");
        commands.accept("setblock " + coordinates(SIGN) + " minecraft:air");
        commands.accept("setblock " + coordinates(CHEST) + " minecraft:chest[facing=north]");
        commands.accept("setblock " + coordinates(SIGN) + " minecraft:oak_wall_sign[facing=north]");
        commands.accept("tp @a " + (SIGN.getX() + 0.5) + " " + SIGN.getY() + " " + (SIGN.getZ() - 1.3) + " 0 40");
        context.waitTicks(30);
    }

    private static String coordinates(BlockPos pos) {
        return pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }

    private void openSign() {
        qa.useOn(SIGN, Direction.NORTH);
        boolean open = qa.waitUntil(client -> client.gui.screen() instanceof AbstractSignEditScreen, 60);
        qa.check("the sign edit screen opens", open, qa.screenName());
        context.waitTicks(10);
    }

    private List<String> typed() {
        return context.computeOnClient(client -> Qa.widgets(client).stream()
                .filter(EditBox.class::isInstance).map(widget -> ((EditBox) widget).getValue()).toList());
    }

    private boolean hasButton(String label) {
        return context.computeOnClient(client -> Qa.widgets(client).stream()
                .anyMatch(widget -> widget instanceof Button button && button.getMessage().getString().equals(label)));
    }

    private List<Component> signLines(BlockPos pos) {
        return context.computeOnClient(client -> client.level.getBlockEntity(pos) instanceof SignBlockEntity sign
                ? sign.getText(SignTextSlot.FRONT).getMessages(false) : List.of());
    }

    private static Integer colorOf(Component line) {
        return line.getStyle().getColor() == null ? null : line.getStyle().getColor().getValue();
    }

    private void press(int key) {
        context.getInput().pressKey(key);
        context.waitTicks(4);
    }

    private void type(String text) {
        context.getInput().typeChars(text);
        context.waitTicks(4);
    }

    // ---- with Tally on the server -----------------------------------------------------------------------------

    private void helper() {
        connect();
        qa.console("setblock " + coordinates(CHEST.east(3)) + " minecraft:chest[facing=north]");
        qa.console("setblock " + coordinates(SIGN.east(3)) + " minecraft:oak_wall_sign[facing=north]{front_text:{messages:[\"Spruce Logs\",\"\",\"\",\"\"]}}");
        placeSignedChest(qa::console);

        qa.section("writing a rule");
        openSign();
        qa.check("the helper is there", hasButton("Helper: On") && hasButton("Sorting rules"), qa.screenName());
        qa.screenshot("01-helper-empty");
        type("spruce pl");
        qa.screenshot("02-helper-suggestions");
        press(InputConstants.KEY_TAB);
        qa.check("Tab takes the first suggestion", typed().getFirst().startsWith("spruce pl") && typed().getFirst().length() > 9, typed());
        press(InputConstants.KEY_RETURN);
        type("spruce");
        press(InputConstants.KEY_RETURN);
        type("-leaves");
        press(InputConstants.KEY_RETURN);
        type("blorp");
        qa.screenshot("03-helper-preview");
        context.clickScreenButton("Sorting rules");
        context.waitTicks(4);
        qa.screenshot("04-helper-cheat-sheet");
        context.clickScreenButton("Helper: On");
        context.waitTicks(4);
        qa.check("the helper can be switched off", hasButton("Helper: Off"), "");
        qa.screenshot("05-helper-off");
        context.clickScreenButton("Helper: Off");
        List<String> text = typed();
        qa.overlay();
        press(InputConstants.KEY_ESCAPE);
        context.waitTicks(15);

        qa.section("the finished sign");
        List<Component> lines = signLines(SIGN);
        qa.check("the text is what was typed", lines.stream().map(Component::getString).toList().equals(text), lines);
        qa.check("understood lines have the working colour", Integer.valueOf(WORKING_COLOR).equals(colorOf(lines.get(0)))
                && Integer.valueOf(WORKING_COLOR).equals(colorOf(lines.get(2))), lines);
        qa.check("the other line has the other colour", Integer.valueOf(NOT_UNDERSTOOD_COLOR).equals(colorOf(lines.get(3))), lines);
        qa.check("the action bar says what it does", QaMessages.takeOverlay().stream().anyMatch(line -> line.startsWith("Golems sort here:")
                && line.contains("blorp")), "");
        qa.screenshot("06-finished-sign");

        qa.section("editing it again");
        openSign();
        qa.check("the coloured text comes back plain", typed().equals(text), typed());
        press(InputConstants.KEY_ESCAPE);

        qa.section("a dump");
        placeSignedChest(qa::console);
        openSign();
        type("#du");
        press(InputConstants.KEY_TAB);
        qa.check("Tab completes #Dump", typed().getFirst().equals("#Dump"), typed());
        qa.screenshot("07-helper-dump");
        qa.overlay();
        press(InputConstants.KEY_ESCAPE);
        context.waitTicks(15);
        qa.check("the dump line has the working colour", Integer.valueOf(WORKING_COLOR).equals(colorOf(signLines(SIGN).getFirst())), signLines(SIGN));
        qa.check("the action bar explains the dump", QaMessages.takeOverlay().contains("Golems sort here: whatever no other chest has or asks for"), "");
        qa.screenshot("08-dump-sign");

        qa.section("a group");
        placeSignedChest(qa::console);
        openSign();
        type("#spr");
        qa.screenshot("09-helper-group-suggestions");
        press(InputConstants.KEY_TAB);
        qa.check("Tab completes the group, not a longer tag", typed().getFirst().equals("#spruce"), typed());
        qa.screenshot("10-helper-group-preview");
        press(InputConstants.KEY_TAB);
        type("#dark o");
        press(InputConstants.KEY_TAB);
        qa.check("Tab goes on from a finished group, and completes names with spaces", typed().subList(0, 2).equals(List.of("#spruce", "#dark oak")), typed());
        press(InputConstants.KEY_RETURN);
        type("-#planks");
        qa.screenshot("11-helper-groups");
        qa.overlay();
        press(InputConstants.KEY_ESCAPE);
        context.waitTicks(15);
        qa.check("group lines have the working colour", signLines(SIGN).subList(0, 3).stream().allMatch(line -> Integer.valueOf(WORKING_COLOR).equals(colorOf(line))),
                signLines(SIGN));
        qa.check("the action bar names items", QaMessages.takeOverlay().stream().anyMatch(line -> line.startsWith("Golems sort here:") && line.contains("Spruce")), "");
        qa.screenshot("12-group-sign");

        qa.section("one rule over several lines");
        placeSignedChest(qa::console);
        openSign();
        type("#iron");
        qa.screenshot("13-helper-metal-suggestions");
        press(InputConstants.KEY_RETURN);
        type("-#arm");
        press(InputConstants.KEY_TAB);
        press(InputConstants.KEY_RETURN);
        type("#light_blue_");
        press(InputConstants.KEY_RETURN);
        type("woo");
        press(InputConstants.KEY_TAB);
        qa.check("suggestions follow a rule to the next line", typed().equals(List.of("#iron", "-#armor", "#light_blue_", "wool")), typed());
        qa.screenshot("14-helper-joined-lines");
        qa.overlay();
        press(InputConstants.KEY_ESCAPE);
        context.waitTicks(15);
        qa.check("all four lines have the working colour", signLines(SIGN).stream().allMatch(line -> Integer.valueOf(WORKING_COLOR).equals(colorOf(line))),
                signLines(SIGN));
        qa.check("the action bar counts what is left of iron, and one wool", QaMessages.takeOverlay().stream()
                .anyMatch(line -> line.startsWith("Golems sort here: Light Blue Wool, Iron ") && line.endsWith("+15 more")), "");
        qa.screenshot("15-joined-sign");

        qa.section("a farm");
        placeSignedChest(qa::console);
        openSign();
        type("#iron_f");
        press(InputConstants.KEY_TAB);
        qa.check("Tab completes the farm", typed().getFirst().equals("#iron_farm"), typed());
        qa.screenshot("16-helper-farm");
        press(InputConstants.KEY_ESCAPE);

        qa.section("the short namespace");
        placeSignedChest(qa::console);
        openSign();
        type("#m:pla");
        qa.screenshot("17-helper-short-tag-suggestions");
        press(InputConstants.KEY_TAB);
        press(InputConstants.KEY_RETURN);
        type("-m:oak_pl");
        press(InputConstants.KEY_TAB);
        press(InputConstants.KEY_RETURN);
        type("minecraft:stone");
        qa.check("Tab completes tags and items after m:", typed().subList(0, 3).equals(List.of("#m:planks", "-m:oak_planks", "minecraft:stone")), typed());
        qa.screenshot("18-helper-short-namespace");
        qa.overlay();
        press(InputConstants.KEY_ESCAPE);
        context.waitTicks(15);
        qa.check("lines with a namespace have the working colour", signLines(SIGN).subList(0, 3).stream()
                .allMatch(line -> Integer.valueOf(WORKING_COLOR).equals(colorOf(line))), signLines(SIGN));
        qa.check("the action bar names the items", QaMessages.takeOverlay().stream()
                .anyMatch(line -> line.startsWith("Golems sort here: Stone, ") && line.contains("Planks") && !line.contains("m:")), "");
        qa.screenshot("19-short-namespace-sign");
    }

    private void ledger() {
        connect();
        qa.console("setblock " + coordinates(SIGN) + " minecraft:air");
        qa.console("setblock " + coordinates(CHEST) + " minecraft:chest[facing=north]");
        placeSignedChest(qa::console);
        qa.console("gamemode survival @a");
        qa.console("clear @a");
        qa.console("give @a " + LEDGER);
        qa.console("give @a minecraft:dirt 12");
        qa.console("give @a minecraft:shulker_box");

        qa.section("writing the list");
        qa.overlay();
        context.runOnClient(client -> client.gameMode.useItem(client.player, InteractionHand.MAIN_HAND));
        boolean open = qa.waitUntil(client -> client.gui.screen() instanceof ContainerScreen, 60);
        qa.check("using the ledger opens a chest screen", open, qa.screenName());
        int hotbar = 54 + 27;
        click(hotbar + 1, 0, ContainerInput.PICKUP);
        click(hotbar + 2, 0, ContainerInput.QUICK_MOVE);
        qa.check("the list shows both items", itemsAt(0, 3).equals(List.of("minecraft:dirt", "minecraft:shulker_box", "minecraft:air")), itemsAt(0, 3));
        qa.check("the inventory still has them, and nothing is on the cursor", itemsAt(hotbar, 3).equals(List.of("minecraft:enchanted_book", "minecraft:dirt",
                "minecraft:shulker_box")) && carried().equals("minecraft:air"), itemsAt(hotbar, 3) + " " + carried());
        qa.check("the action bar counts", qa.overlay().contains("Shulker Box added, 2 items on the list"), "");
        qa.screenshot("20-ledger-screen");
        click(1, 0, ContainerInput.PICKUP);
        qa.check("a click takes an entry off", itemsAt(0, 2).equals(List.of("minecraft:dirt", "minecraft:air")), itemsAt(0, 2));
        press(InputConstants.KEY_ESCAPE);

        qa.section("in a chest");
        qa.useOn(CHEST, Direction.UP);
        qa.check("the chest opens", qa.waitUntil(client -> client.gui.screen() instanceof ContainerScreen, 60), qa.screenName());
        int hotbarBelowChest = 27 + 27;
        click(hotbarBelowChest, 0, ContainerInput.PICKUP);
        click(hotbarBelowChest + 2, 0, ContainerInput.PICKUP);
        qa.check("the ledger on the cursor takes up what it is clicked on", qa.overlay().contains("Shulker Box added, 2 items on the list")
                && carried().equals("minecraft:enchanted_book"), carried());
        click(4, 0, ContainerInput.PICKUP);
        qa.check("the ledger lies in the chest", itemsAt(4, 1).equals(List.of("minecraft:enchanted_book")), itemsAt(0, 9));
        press(InputConstants.KEY_ESCAPE);
        openSign();
        type("Spruce Planks");
        context.waitTicks(20);
        qa.screenshot("21-helper-with-ledger");
        qa.overlay();
        press(InputConstants.KEY_ESCAPE);
        context.waitTicks(15);
        qa.check("the action bar names what sign and ledger ask for", QaMessages.takeOverlay().stream().anyMatch(line -> line.startsWith("Golems sort here:")
                && line.contains("Dirt") && line.contains("Spruce Planks")), "");
        qa.screenshot("22-sign-and-ledger");
    }

    private void click(int slot, int button, ContainerInput input) {
        context.runOnClient(client -> client.gameMode.handleContainerInput(client.player.containerMenu.containerId, slot, button, input, client.player));
        context.waitTicks(8);
    }

    private List<String> itemsAt(int firstSlot, int count) {
        return context.computeOnClient(client -> client.player.containerMenu.slots.subList(firstSlot, firstSlot + count).stream()
                .map(slot -> slot.getItem().getItem().toString()).toList());
    }

    private String carried() {
        return context.computeOnClient(client -> client.player.containerMenu.getCarried().getItem().toString());
    }

    // ---- without Tally on the server --------------------------------------------------------------------------

    private void plain() {
        connect();
        placeSignedChest(qa::console);

        qa.section("a sign as in vanilla");
        openSign();
        qa.check("no helper", !hasButton("Helper: On") && !hasButton("Sorting rules"), qa.screenName());
        type("spruce pl");
        qa.screenshot("01-no-helper");
        press(InputConstants.KEY_ESCAPE);
        context.waitTicks(15);
        List<Component> lines = signLines(SIGN);
        qa.check("the text is saved", lines.getFirst().getString().equals("spruce pl"), lines);
        qa.check("nothing is coloured", colorOf(lines.getFirst()) == null, lines);
        qa.check("still connected", context.computeOnClient(client -> client.level != null && client.getConnection().getConnection().isConnected()), "");
    }

    // ---- single player ----------------------------------------------------------------------------------------

    private void single() {
        qa.section("single player");
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            context.waitTicks(40);
            BlockPos ground = context.computeOnClient(client -> client.player.blockPosition());
            BlockPos chest = ground.offset(3, 0, 4);
            BlockPos sign = chest.north();
            BlockPos copper = ground.offset(-3, 0, 4);
            BlockPos listed = ground.offset(3, 0, 7);
            Consumer<String> command = world.getServer()::runCommand;
            command.accept("gamemode creative @a");
            command.accept("setblock " + coordinates(chest) + " minecraft:chest[facing=north]");
            command.accept("setblock " + coordinates(sign) + " minecraft:oak_wall_sign[facing=north]{front_text:{messages:[\"Spruce Logs\",\"\",\"\",\"\"]}}");
            command.accept("setblock " + coordinates(copper) + " minecraft:copper_chest[facing=north]{Items:[{Slot:0b,id:\"minecraft:spruce_log\",count:64},{Slot:1b,id:\"minecraft:dirt\",count:20}]}");
            command.accept("setblock " + coordinates(listed) + " minecraft:chest[facing=north]{Items:[{Slot:0b,id:\"minecraft:enchanted_book\",count:1,"
                    + "components:{\"minecraft:custom_data\":{\"tally:ledger\":{items:[\"minecraft:dirt\"]}}}}]}");
            command.accept("summon minecraft:copper_golem " + coordinates(ground.offset(0, 0, 5)));
            int waited = world.getServer().waitFor(server -> server.overworld().getBlockEntity(chest) instanceof Container container
                    && container.countItem(Items.SPRUCE_LOG) == 64, 1200);
            qa.check("a golem brings the whole stack", true, waited + " ticks");
            waited = world.getServer().waitFor(server -> server.overworld().getBlockEntity(listed) instanceof Container container
                    && container.countItem(Items.DIRT) == 20, 1200);
            qa.check("a golem brings what the ledger lists", true, waited + " ticks");
            context.waitTicks(10);
            List<Component> lines = signLines(sign);
            qa.check("the sign has the working colour", Integer.valueOf(WORKING_COLOR).equals(colorOf(lines.getFirst())), lines);
            command.accept("tp @a " + (sign.getX() + 0.5) + " " + sign.getY() + " " + (sign.getZ() - 1.3) + " 0 40");
            context.waitTicks(20);
            qa.useOn(sign, Direction.NORTH);
            boolean open = qa.waitUntil(client -> client.gui.screen() instanceof AbstractSignEditScreen, 60);
            context.waitTicks(10);
            qa.check("the helper is there", open && hasButton("Helper: On"), qa.screenName());
            qa.screenshot("01-single-player-helper");
            press(InputConstants.KEY_ESCAPE);
        }
    }
}
