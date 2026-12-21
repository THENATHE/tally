package com.thenathe.tally.qa;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Helpers for the scenarios: checks and the result file, commands, the server console, clicks and screenshots.
 * Nothing here uses Tally's own classes, so the same driver works in a client without it.
 */
final class Qa {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    final ClientGameTestContext context;
    final Path runDir;
    final Path serverDir;
    private final JsonObject result = new JsonObject();
    private final JsonArray checks = new JsonArray();
    private int failures;
    private String section = "";

    Qa(ClientGameTestContext context, String scenario) {
        this.context = context;
        this.runDir = Path.of(System.getProperty("user.dir"));
        this.serverDir = Path.of(System.getProperty("tally.qa.serverDir", runDir.toString()));
        result.addProperty("scenario", scenario);
        result.add("checks", checks);
    }

    void section(String name) {
        section = name;
        System.out.println("[tally-qa] ---- " + name);
    }

    boolean check(String name, boolean passed, Object detail) {
        JsonObject check = new JsonObject();
        check.addProperty("section", section);
        check.addProperty("name", name);
        check.addProperty("passed", passed);
        check.addProperty("detail", String.valueOf(detail));
        checks.add(check);
        if (!passed) {
            failures++;
        }
        System.out.println("[tally-qa] " + (passed ? "PASS " : "FAIL ") + "[" + section + "] " + name + " :: " + detail);
        write();
        return passed;
    }

    void note(String key, Object value) {
        result.add(key, GSON.toJsonTree(value));
        write();
    }

    void write() {
        result.addProperty("failures", failures);
        result.addProperty("passed", failures == 0);
        try {
            Files.writeString(runDir.resolve("qa-result.json"), GSON.toJson(result));
        } catch (IOException exception) {
            throw new RuntimeException(exception);
        }
    }

    // ---- commands ------------------------------------------------------------------------------

    /** A command the player types. */
    void command(String command) {
        context.runOnClient(client -> client.player.connection.sendCommand(command));
        context.waitTicks(5);
    }

    /** A line for the dedicated server's console, through run_server.py. */
    void console(String line) {
        try {
            Files.writeString(serverDir.resolve("console-command.txt"), line + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException exception) {
            throw new RuntimeException(exception);
        }
        context.waitTicks(20);
    }

    // ---- the player ------------------------------------------------------------------------------

    void useOn(BlockPos pos, Direction face) {
        Vec3 hit = Vec3.atCenterOf(pos).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
        context.runOnClient(client -> client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND, new BlockHitResult(hit, face, pos, false)));
        context.waitTicks(10);
    }

    String blockAt(BlockPos pos) {
        return context.computeOnClient(client -> client.level.getBlockState(pos).toString());
    }

    boolean waitUntil(Predicate<Minecraft> condition, int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            if (context.computeOnClient(condition::test)) {
                return true;
            }
            context.waitTick();
        }
        return context.computeOnClient(condition::test);
    }

    /** The action bar lines received since the last call, after a short wait for them to arrive. */
    List<String> overlay() {
        context.waitTicks(4);
        return QaMessages.takeOverlay();
    }

    // ---- screens -----------------------------------------------------------------------------------

    String screenName() {
        return context.computeOnClient(client -> client.gui.screen() == null ? "none"
                : client.gui.screen().getClass().getSimpleName() + " \"" + client.gui.screen().getTitle().getString() + "\"");
    }

    /** Every widget on the open screen, nested ones included. */
    static List<GuiEventListener> widgets(Minecraft client) {
        List<GuiEventListener> found = new ArrayList<>();
        if (client.gui.screen() != null) {
            collect(client.gui.screen(), found);
        }
        return found;
    }

    private static void collect(ContainerEventHandler container, List<GuiEventListener> into) {
        for (GuiEventListener child : container.children()) {
            into.add(child);
            if (child instanceof ContainerEventHandler nested) {
                collect(nested, into);
            }
        }
    }

    /** A screenshot with the hotbar and action bar showing. */
    void screenshot(String name) {
        context.runOnClient(client -> client.gui.toastManager().clear());
        context.waitTicks(2);
        context.takeScreenshot(name);
    }
}
