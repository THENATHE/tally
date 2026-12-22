package com.thenathe.tally.sign;

import com.thenathe.tally.Faults;
import com.thenathe.tally.Tally;
import com.thenathe.tally.config.TallyConfig;
import com.thenathe.tally.rules.LineStatus;
import com.thenathe.tally.storage.SignLines;
import java.util.List;
import java.util.Set;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.material.MapColor;

/**
 * Shows on the sign itself which lines the golems act on. Only the copy sent to players is coloured, as ordinary
 * styled text that every client draws, so there is nothing to undo when a sign stops being a rule or the mod is
 * removed, and nothing for the rule reader or the sign editor to trip over.
 */
public final class SignColors {
    /** Oak, birch, cherry, pale oak and bamboo. No one colour can be read on these and on dark wood too. */
    private static final Set<MapColor> PALE_WOOD = Set.of(MapColor.WOOD, MapColor.SAND, MapColor.TERRACOTTA_WHITE,
            MapColor.QUARTZ, MapColor.COLOR_YELLOW);

    private SignColors() {
    }

    public static CompoundTag apply(ServerLevel level, SignBlockEntity sign, CompoundTag tag) {
        if (!level.getServer().isSameThread()) {
            return tag;
        }
        try {
            SignLines lines = Tally.index(level).showing(sign);
            return lines.statuses().isEmpty() ? tag : withColors(level, sign, tag, lines);
        } catch (RuntimeException fault) {
            Faults.report("colouring the sign at " + sign.getBlockPos().toShortString(), fault);
            return tag;
        }
    }

    private static CompoundTag withColors(ServerLevel level, SignBlockEntity sign, CompoundTag tag, SignLines lines) {
        HolderLookup.Provider registries = level.registryAccess();
        RegistryOps<Tag> ops = registries.createSerializationContext(NbtOps.INSTANCE);
        boolean paleWood = PALE_WOOD.contains(sign.getBlockState().getMapColor(level, sign.getBlockPos()));
        for (SignTextSlot side : SignTextSlot.values()) {
            SignText colored = color(sign.getText(side), lines.side(side), paleWood);
            String key = side == SignTextSlot.FRONT ? "front_text" : "back_text";
            SignText.CODEC.encodeStart(ops, colored).ifSuccess(text -> tag.put(key, text));
        }
        return tag;
    }

    /** The same text with a colour on each line that means something to golems, or was meant to. */
    public static SignText color(SignText text, List<LineStatus> statuses, boolean paleWood) {
        TallyConfig config = TallyConfig.get();
        TextColor working = TallyConfig.color(paleWood ? config.workingColor : config.workingColorOnDarkWood);
        TextColor notUnderstood = TallyConfig.color(paleWood ? config.notUnderstoodColor : config.notUnderstoodColorOnDarkWood);
        // SignText.Mutable starts its filtered lines from the unfiltered ones, so both lists are set explicitly.
        List<Component> plain = text.getMessages(false);
        List<Component> filtered = text.getMessages(true);
        SignText.Mutable colored = text.asMutable();
        for (int line = 0; line < SignText.LINES; line++) {
            TextColor color = switch (statuses.get(line)) {
                case UNDERSTOOD -> working;
                case NOT_UNDERSTOOD -> notUnderstood;
                case BLANK -> null;
            };
            colored.setLine(line, withColor(plain.get(line), color), withColor(filtered.get(line), color));
        }
        return colored.asImmutable();
    }

    private static Component withColor(Component line, TextColor color) {
        return color == null ? line : line.copy().withStyle(style -> style.withColor(color));
    }
}
