package com.thenathe.tally.client;

import com.thenathe.tally.client.mixin.AbstractSignEditScreenAccessor;
import com.thenathe.tally.network.HelperNetworking;
import com.thenathe.tally.rules.ChestRule;
import com.thenathe.tally.rules.LineStatus;
import com.thenathe.tally.rules.RuleCompiler;
import com.thenathe.tally.rules.RuleCompletions;
import com.thenathe.tally.rules.Specificity;
import com.thenathe.tally.sign.RuleSummary;
import com.thenathe.tally.storage.SignTexts;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.StringUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;

/**
 * Help beside the sign on the sign edit screen: on the left what golems make of the text so far, on the right how
 * the line could go on, or the cheat sheet. Only for signs on chests golems sort into.
 */
final class SignHelper {
    private static final int SIGN_HALF_WIDTH = 60;
    private static final int MARGIN = 8;
    private static final int MIN_PANEL_WIDTH = 90;
    private static final int MAX_PANEL_WIDTH = 170;
    private static final int PANEL_TOP = 28;
    private static final int LINE_HEIGHT = 10;
    private static final int ITEM_SIZE = 16;
    private static final int SUGGESTIONS = 8;
    private static final int NAMES_SHOWN = 4;
    private static final int CHEAT_SHEET_LINES = 14;
    /** Of the other chest's rule, which with a ledger in it can be dozens of items. */
    private static final int RULE_LENGTH_SHOWN = 120;

    private static final int TITLE_COLOR = 0xFFFFFFFF;
    private static final int TEXT_COLOR = 0xFFC8C8C8;
    private static final int FAINT_COLOR = 0xFF8C8C8C;
    private static final int GOOD_COLOR = 0xFF55FF55;
    private static final int BAD_COLOR = 0xFFFF5555;
    private static final int HIGHLIGHT_COLOR = 0xFFFFFF55;

    /** The helper on the open screen, for the server's answer to find. */
    private static SignHelper active;

    /**
     * @param text      one line, or several that are read as one
     * @param items     what the line brings to the chest, without what other lines leave out, or what it leaves out itself;
     *                  empty for a dump, which depends on every other sign
     * @param leavesOut whether the line keeps its items out of the chest
     */
    private record LinePreview(String text, LineStatus status, List<Item> items, boolean leavesOut, boolean dump) {
    }

    /** A suggestion where it was last drawn. */
    private record SuggestionRow(RuleCompletions.Completion completion, boolean fits, int top) {
    }

    private final AbstractSignEditScreen screen;
    private final SignBlockEntity sign;
    private final SignTextSlot side;
    private final List<BlockPos> chest;
    private final List<EditBox> lines;
    private final Font font;
    private boolean cheatSheet;
    private List<List<String>> nearby = List.of();
    private List<String> ledgers = List.of();

    private List<String> previewedText = List.of();
    private EditBox previewedLine;
    private List<LinePreview> previews = List.of();
    private List<SuggestionRow> suggestions = List.of();
    private Component result = Component.empty();
    private Component competition;

    private SignHelper(AbstractSignEditScreen screen, SignBlockEntity sign, SignTextSlot side, List<BlockPos> chest, List<EditBox> lines) {
        this.screen = screen;
        this.sign = sign;
        this.side = side;
        this.chest = chest;
        this.lines = lines;
        this.font = Minecraft.getInstance().font;
    }

    /** Runs each time the screen is laid out, also after the window was resized. */
    static void attach(AbstractSignEditScreen screen) {
        if (!ServerRules.areActive()) {
            return;
        }
        AbstractSignEditScreenAccessor accessor = (AbstractSignEditScreenAccessor) screen;
        SignBlockEntity sign = accessor.tally$sign();
        List<BlockPos> chest = ServerRules.chestOf(sign);
        List<EditBox> lines = Screens.getWidgets(screen).stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).toList();
        if (chest.isEmpty() || lines.size() != SignText.LINES) {
            return;
        }

        SignHelper helper = new SignHelper(screen, sign, accessor.tally$side(), chest, lines);
        active = helper;
        helper.addButtons();
        ScreenEvents.afterExtract(screen).register((drawn, graphics) -> helper.draw(graphics));
        ScreenEvents.remove(screen).register(closed -> active = null);
        ScreenKeyboardEvents.allowKeyPress(screen).register((pressed, event) -> !helper.keyPressed(event));
        ScreenMouseEvents.allowMouseClick(screen).register((clicked, event) -> !helper.mouseClicked(event));
        if (ClientPlayNetworking.canSend(HelperNetworking.NearbyRequest.TYPE)) {
            ClientPlayNetworking.send(new HelperNetworking.NearbyRequest(sign.getBlockPos()));
        }
    }

    static void nearbyRulesReceived(HelperNetworking.NearbyRules payload) {
        if (active != null && active.sign.getBlockPos().equals(payload.sign())) {
            active.nearby = payload.chests();
            active.previewedLine = null;
        }
    }

    static void ledgerLinesReceived(HelperNetworking.LedgerLines payload) {
        if (active != null && active.sign.getBlockPos().equals(payload.sign())) {
            active.ledgers = payload.lines();
            active.previewedLine = null;
        }
    }

    private void addButtons() {
        int width = Math.min(panelWidth(), 90);
        int y = screen.height - 27;
        Button toggle = Button.builder(toggleLabel(), button -> {
            ClientSettings settings = ClientSettings.get();
            settings.signHelper = !settings.signHelper;
            settings.save();
            button.setMessage(toggleLabel());
        }).bounds(MARGIN, y, width, 20).tooltip(Tooltip.create(Component.translatable("tally.helper.toggle.tooltip"))).build();
        Button rules = Button.builder(Component.translatable("tally.helper.cheat_sheet"), button -> cheatSheet = !cheatSheet)
                .bounds(screen.width - MARGIN - width, y, width, 20).build();
        Screens.getWidgets(screen).add(toggle);
        Screens.getWidgets(screen).add(rules);
    }

    private static Component toggleLabel() {
        return Component.translatable(ClientSettings.get().signHelper ? "tally.helper.on" : "tally.helper.off");
    }

    // ---- what the text means ---------------------------------------------------------------------------------

    /** The line being typed, or null while no line has the focus. */
    private EditBox focusedLine() {
        return lines.stream().filter(EditBox::isFocused).findFirst().orElse(null);
    }

    private void updatePreview() {
        List<String> text = lines.stream().map(EditBox::getValue).toList();
        EditBox focused = focusedLine();
        if (text.equals(previewedText) && focused == previewedLine) {
            return;
        }
        previewedText = text;
        previewedLine = focused;

        List<String> chestLines = allLinesOnChest(text);
        ChestRule<Item> chestRule = ServerRules.rules().rule(chestLines);
        Set<Item> asked = itemsAskedFor(chestLines);
        previews = RuleCompiler.statements(text).stream()
                .map(RuleCompiler.Statement::text)
                .filter(line -> !line.isBlank())
                .map(line -> preview(line, chestRule, asked))
                .toList();
        describeChest(chestRule);
        suggestions = suggestionsFor(focused);
    }

    private static LinePreview preview(String line, ChestRule<Item> chestRule, Set<Item> asked) {
        ChestRule<Item> alone = ServerRules.rules().rule(List.of(line));
        LineStatus status = alone.statuses().getFirst();
        if (alone.isDump()) {
            return new LinePreview(line, status, List.of(), false, true);
        }
        List<Item> items = new ArrayList<>(ServerRules.rules().compiler().matches(line));
        boolean leavesOut = leavesOut(line);
        if (leavesOut && !asked.isEmpty()) {
            items.retainAll(asked);
        } else if (!leavesOut) {
            items.removeIf(item -> chestRule.specificityOf(item) == null);
        }
        return new LinePreview(line, status, items, leavesOut, false);
    }

    /** What the lines would bring to the chest if none of them left anything out. */
    private static Set<Item> itemsAskedFor(List<String> lines) {
        Set<Item> asked = new HashSet<>();
        for (RuleCompiler.Statement statement : RuleCompiler.statements(lines)) {
            if (!statement.text().isBlank() && !leavesOut(statement.text())) {
                asked.addAll(ServerRules.rules().compiler().matches(statement.text()));
            }
        }
        return asked;
    }

    /** Whether there are only exclusions in a line. */
    private static boolean leavesOut(String line) {
        ChestRule<Item> alone = ServerRules.rules().rule(List.of(line));
        return ServerRules.rules().compiler().matches(line).stream().anyMatch(item -> alone.specificityOf(item) == null);
    }

    /** Both sides of this sign, one of them as it is being typed, every other sign on the chest and the ledgers in it. */
    private List<String> allLinesOnChest(List<String> typed) {
        List<String> all = new ArrayList<>(SignTexts.plainLines(sign));
        int firstTyped = side == SignTextSlot.FRONT ? 0 : SignText.LINES;
        for (int line = 0; line < SignText.LINES; line++) {
            all.set(firstTyped + line, typed.get(line));
        }
        all.addAll(ServerRules.linesOfOtherSigns(sign, chest));
        all.addAll(ledgers);
        return all;
    }

    /** What stands before a line that goes on with the rule of the line above, as it would read in one line; otherwise empty. */
    private String unfinishedAbove(EditBox line) {
        List<String> upToHere = lines.subList(0, lines.indexOf(line)).stream().map(EditBox::getValue).collect(Collectors.toList());
        upToHere.add("x");
        RuleCompiler.Statement last = RuleCompiler.statements(upToHere).getLast();
        return last.lines().size() == 1 ? "" : last.text().substring(0, last.text().length() - 1);
    }

    private void describeChest(ChestRule<Item> rule) {
        competition = null;
        if (!rule.isRule()) {
            result = Component.translatable("tally.helper.no_rule");
            return;
        }
        result = rule.hasCatchAll() || rule.isDump()
                ? Component.translatable("tally.helper.accepts_rest", RuleSummary.describe(rule, NAMES_SHOWN))
                : Component.translatable("tally.helper.accepts", itemCount(rule.accepted().size()), RuleSummary.describe(rule, NAMES_SHOWN));

        int lost = 0;
        List<String> winner = null;
        for (Map.Entry<Item, Specificity> entry : rule.accepted().entrySet()) {
            List<String> better = betterChestNearby(entry.getKey(), entry.getValue());
            if (better != null) {
                lost++;
                winner = winner == null ? better : winner;
            }
        }
        if (lost > 0) {
            competition = Component.translatable("tally.helper.better_nearby", lost, StringUtil.truncateStringIfNecessary(String.join(" / ", winner), RULE_LENGTH_SHOWN, true));
        }
    }

    private List<String> betterChestNearby(Item item, Specificity here) {
        for (List<String> other : nearby) {
            Specificity there = ServerRules.rules().rule(other).specificityOf(item);
            if (there != null && there.compareTo(here) > 0) {
                return other;
            }
        }
        return null;
    }

    private List<SuggestionRow> suggestionsFor(EditBox line) {
        if (line == null) {
            return List.of();
        }
        List<SuggestionRow> rows = new ArrayList<>();
        int top = panelTop() + LINE_HEIGHT + 3;
        String above = unfinishedAbove(line);
        for (RuleCompletions.Completion completion : ServerRules.completions().complete(above + line.getValue(), SUGGESTIONS)) {
            if (completion.line().startsWith(above)) {
                String own = completion.line().substring(above.length());
                rows.add(new SuggestionRow(new RuleCompletions.Completion(own, completion.matches(), completion.about()), font.width(own) <= sign.getMaxTextLineWidth(), 0));
            }
        }
        // What the sign has room for comes first, so Tab always takes something that works.
        rows.sort(Comparator.comparing(row -> !row.fits()));
        for (int index = 0; index < rows.size(); index++) {
            SuggestionRow row = rows.get(index);
            rows.set(index, new SuggestionRow(row.completion(), row.fits(), top + index * LINE_HEIGHT));
        }
        return rows;
    }

    // ---- input -----------------------------------------------------------------------------------------------

    private boolean isShown() {
        return ClientSettings.get().signHelper && panelWidth() >= MIN_PANEL_WIDTH;
    }

    /** Tab takes the first suggestion; without one, or once it is written out, it moves on to the next line as usual. */
    private boolean keyPressed(KeyEvent event) {
        if (!isShown() || cheatSheet || !event.isCycleFocus() || event.hasShiftDown() || suggestions.isEmpty()) {
            return false;
        }
        return take(suggestions.getFirst());
    }

    private boolean mouseClicked(MouseButtonEvent event) {
        if (!isShown() || cheatSheet || !event.isLeftMouse()) {
            return false;
        }
        SuggestionRow row = suggestionAt(event.x(), event.y());
        return row != null && take(row);
    }

    private SuggestionRow suggestionAt(double x, double y) {
        if (x < rightPanelX() || x >= rightPanelX() + panelWidth()) {
            return null;
        }
        return suggestions.stream().filter(row -> y >= row.top() && y < row.top() + LINE_HEIGHT).findFirst().orElse(null);
    }

    private boolean take(SuggestionRow row) {
        EditBox line = focusedLine();
        if (line == null || !row.fits() || line.getValue().equals(row.completion().line())) {
            return false;
        }
        line.setValue(row.completion().line());
        return true;
    }

    // ---- drawing ---------------------------------------------------------------------------------------------

    private int panelWidth() {
        return Math.min(MAX_PANEL_WIDTH, screen.width / 2 - SIGN_HALF_WIDTH - MARGIN);
    }

    private int panelTop() {
        return PANEL_TOP;
    }

    private int rightPanelX() {
        return screen.width - MARGIN - panelWidth();
    }

    private void draw(GuiGraphicsExtractor graphics) {
        if (!isShown()) {
            return;
        }
        updatePreview();
        drawMeaning(graphics);
        if (cheatSheet) {
            drawCheatSheet(graphics);
        } else {
            drawSuggestions(graphics);
        }
    }

    private void drawMeaning(GuiGraphicsExtractor graphics) {
        int width = panelWidth();
        List<FormattedCharSequence> resultLines = font.split(result, width);
        List<FormattedCharSequence> competitionLines = competition == null ? List.of() : font.split(competition, width);
        int previewHeight = previews.stream().mapToInt(preview -> LINE_HEIGHT + (preview.items().isEmpty() ? 0 : ITEM_SIZE + 2)).sum();
        int height = LINE_HEIGHT + 3 + previewHeight + 3 + (resultLines.size() + competitionLines.size()) * LINE_HEIGHT;
        int y = panelTop();
        TooltipRenderUtil.extractTooltipBackground(graphics, MARGIN, y, width, height, null);
        graphics.text(font, Component.translatable("tally.helper.meaning"), MARGIN, y, TITLE_COLOR);
        y += LINE_HEIGHT + 3;
        for (LinePreview preview : previews) {
            y = drawLinePreview(graphics, preview, y);
        }
        y += 3;
        for (FormattedCharSequence line : resultLines) {
            graphics.text(font, line, MARGIN, y, TEXT_COLOR);
            y += LINE_HEIGHT;
        }
        for (FormattedCharSequence line : competitionLines) {
            graphics.text(font, line, MARGIN, y, HIGHLIGHT_COLOR);
            y += LINE_HEIGHT;
        }
    }

    private int drawLinePreview(GuiGraphicsExtractor graphics, LinePreview preview, int top) {
        boolean understood = preview.status() == LineStatus.UNDERSTOOD;
        Component count = understood ? countOf(preview) : Component.translatable("tally.helper.not_understood");
        int right = MARGIN + panelWidth();
        int countWidth = font.width(count);
        String text = font.plainSubstrByWidth(preview.text(), panelWidth() - countWidth - 6);
        graphics.text(font, text, MARGIN, top, understood ? GOOD_COLOR : BAD_COLOR);
        graphics.text(font, count, right - countWidth, top, FAINT_COLOR);
        int y = top + LINE_HEIGHT;
        if (preview.items().isEmpty()) {
            return y;
        }
        int shown = Math.min(preview.items().size(), panelWidth() / (ITEM_SIZE + 1));
        for (int index = 0; index < shown; index++) {
            graphics.fakeItem(preview.items().get(index).getDefaultInstance(), MARGIN + index * (ITEM_SIZE + 1), y);
        }
        return y + ITEM_SIZE + 2;
    }

    private static Component countOf(LinePreview preview) {
        if (preview.dump()) {
            return Component.translatable("tally.helper.dump");
        }
        int items = preview.items().size();
        return preview.leavesOut() ? Component.translatable("tally.helper.left_out", items) : itemCount(items);
    }

    private static Component itemCount(int items) {
        return items == 1 ? Component.translatable("tally.helper.one_item") : Component.translatable("tally.helper.items", items);
    }

    private void drawSuggestions(GuiGraphicsExtractor graphics) {
        EditBox line = focusedLine();
        if (line == null) {
            return;
        }
        int x = rightPanelX();
        int width = panelWidth();
        int y = panelTop();
        List<FormattedCharSequence> hint = suggestions.isEmpty()
                ? font.split(Component.translatable(line.getValue().isBlank() ? "tally.helper.start" : "tally.helper.no_suggestions"), width)
                : List.of();
        SuggestionRow hovered = suggestionAt(graphics.mouseX(), graphics.mouseY());
        SuggestionRow highlighted = hovered != null || suggestions.isEmpty() ? hovered : suggestions.getFirst();
        List<FormattedCharSequence> about = highlighted == null || highlighted.completion().about().isEmpty()
                ? List.of()
                : font.split(Component.literal(highlighted.completion().about()), width);
        boolean full = isNearlyFull(line);
        List<FormattedCharSequence> roomText = font.split(Component.translatable(full ? "tally.helper.line_full" : "tally.helper.line_room"), width);
        int height = LINE_HEIGHT + 3 + (suggestions.size() + hint.size() + about.size() + roomText.size()) * LINE_HEIGHT + 8 + (about.isEmpty() ? 0 : 3);
        TooltipRenderUtil.extractTooltipBackground(graphics, x, y, width, height, null);
        graphics.text(font, Component.translatable(suggestions.isEmpty() ? "tally.helper.suggestions" : "tally.helper.suggestions_tab"), x, y, TITLE_COLOR);
        y += LINE_HEIGHT + 3;
        for (FormattedCharSequence text : hint) {
            graphics.text(font, text, x, y, TEXT_COLOR);
            y += LINE_HEIGHT;
        }
        for (SuggestionRow row : suggestions) {
            drawSuggestion(graphics, row, row == highlighted);
            y += LINE_HEIGHT;
        }
        y += 3;
        for (FormattedCharSequence text : about) {
            graphics.text(font, text, x, y, FAINT_COLOR);
            y += LINE_HEIGHT;
        }
        y += about.isEmpty() ? 0 : 3;
        drawRoomBar(graphics, line, x, y, width, full);
        y += 5;
        for (FormattedCharSequence text : roomText) {
            graphics.text(font, text, x, y, full ? BAD_COLOR : FAINT_COLOR);
            y += LINE_HEIGHT;
        }
    }

    private void drawSuggestion(GuiGraphicsExtractor graphics, SuggestionRow row, boolean highlighted) {
        int x = rightPanelX();
        Component note = row.fits() ? Component.literal(String.valueOf(row.completion().matches())) : Component.translatable("tally.helper.too_long");
        int noteWidth = font.width(note);
        String text = font.plainSubstrByWidth(row.completion().line(), panelWidth() - noteWidth - 6);
        int color = !row.fits() ? FAINT_COLOR : highlighted ? HIGHLIGHT_COLOR : TEXT_COLOR;
        graphics.text(font, text, x, row.top(), color);
        graphics.text(font, note, x + panelWidth() - noteWidth, row.top(), FAINT_COLOR);
    }

    /** The widest common letter no longer fits, so the sign would ignore most further typing. */
    private boolean isNearlyFull(EditBox line) {
        return font.width(line.getValue()) + font.width("e") > sign.getMaxTextLineWidth();
    }

    private void drawRoomBar(GuiGraphicsExtractor graphics, EditBox line, int x, int y, int width, boolean full) {
        int used = Math.min(width, width * font.width(line.getValue()) / sign.getMaxTextLineWidth());
        graphics.fill(x, y, x + width, y + 2, 0xFF3A3A3A);
        graphics.fill(x, y, x + used, y + 2, full ? BAD_COLOR : GOOD_COLOR);
    }

    private void drawCheatSheet(GuiGraphicsExtractor graphics) {
        int x = rightPanelX();
        int width = panelWidth();
        List<FormattedCharSequence> text = new ArrayList<>();
        for (int line = 1; line <= CHEAT_SHEET_LINES; line++) {
            text.addAll(font.split(Component.translatable("tally.cheat_sheet." + line), width));
        }
        int y = panelTop();
        TooltipRenderUtil.extractTooltipBackground(graphics, x, y, width, LINE_HEIGHT + 3 + text.size() * LINE_HEIGHT, null);
        graphics.text(font, Component.translatable("tally.helper.cheat_sheet"), x, y, TITLE_COLOR);
        y += LINE_HEIGHT + 3;
        for (FormattedCharSequence line : text) {
            graphics.text(font, line, x, y, TEXT_COLOR);
            y += LINE_HEIGHT;
        }
    }
}
