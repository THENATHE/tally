package com.thenathe.tally.sign;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.tally.config.TallyConfig;
import com.thenathe.tally.rules.LineStatus;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.entity.SignText;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SignColorsTest {
    private static final List<LineStatus> NO_RULE = List.of(LineStatus.BLANK, LineStatus.BLANK, LineStatus.BLANK, LineStatus.BLANK);

    @BeforeAll
    static void startGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @BeforeEach
    void useDefaults() {
        TallyConfig.use(new TallyConfig());
    }

    private static SignText text(String first, String second) {
        SignText.Mutable text = SignText.EMPTY.asMutable();
        text.setLine(0, Component.literal(first), Component.literal(first));
        text.setLine(1, Component.literal(second), Component.literal("####"));
        return text.asImmutable().withColor(DyeColor.RED).withGlowingText(true);
    }

    private static List<String> strings(SignText text, boolean filtered) {
        return text.getMessages(filtered).stream().map(Component::getString).toList();
    }

    private static TextColor colorOf(SignText text, int line) {
        return text.getMessages(false).get(line).getStyle().getColor();
    }

    @Test
    void coloursLinesWithoutTouchingAnythingElse() {
        SignText plain = text("Spruce Logs", "blorp");
        SignText colored = SignColors.color(plain, List.of(LineStatus.UNDERSTOOD, LineStatus.NOT_UNDERSTOOD, LineStatus.BLANK, LineStatus.BLANK), true);

        assertEquals(TallyConfig.color("#005A10"), colorOf(colored, 0));
        assertEquals(TallyConfig.color("#9E0000"), colorOf(colored, 1));
        assertNull(colorOf(colored, 2));
        assertEquals(strings(plain, false), strings(colored, false));
        assertEquals(strings(plain, true), strings(colored, true), "the chat filter's version");
        assertEquals(DyeColor.RED, colored.getColor());
        assertTrue(colored.hasGlowingText());
        assertNotEquals(plain, colored);
    }

    @Test
    void darkWoodGetsItsOwnShades() {
        SignText colored = SignColors.color(text("Spruce Logs", "blorp"),
                List.of(LineStatus.UNDERSTOOD, LineStatus.NOT_UNDERSTOOD, LineStatus.BLANK, LineStatus.BLANK), false);

        assertEquals(TallyConfig.color("#5CFF5C"), colorOf(colored, 0));
        assertEquals(TallyConfig.color("#FF7A6B"), colorOf(colored, 1));
    }

    @Test
    void aSignWithoutARuleIsSentAsItIs() {
        SignText plain = text("Nate's chest", "");
        assertEquals(plain, SignColors.color(plain, NO_RULE, true));
    }
}
