package com.thenathe.tally.ledger;

import com.thenathe.tally.config.TallyConfig;
import com.thenathe.tally.rules.RuleCompiler;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.ItemEnchantments;

/**
 * What a copper ledger says: a list of items that golems bring to the chest it lies in.
 *
 * <p>A ledger is a vanilla item with a mark in its custom data, so unmodded clients can hold it and a world without
 * Tally keeps a harmless book. That item is the enchanted book, without enchantments: using it does nothing, on the
 * client neither, it doesn't stack, and no recipe or villager takes it. A plain book would end up in a bookshelf or with
 * a librarian. Real bundle contents would show icons, but the game treats those as items and hands them out.
 *
 * @param items the ids on the list, in the order they were added. An id whose mod is gone stays on it
 * @param rule  the ledger's name if it is a rule, such as "#spruce", otherwise empty
 */
public record Ledger(List<String> items, String rule) {
    /** The mark, a compound in {@code minecraft:custom_data}. Saved with every ledger and named in the documentation, so it never changes. */
    public static final String KEY = "tally:ledger";
    /** As many as the largest vanilla screen has slots. */
    public static final int MAX_ITEMS = 54;
    private static final String ITEMS = "items";
    /** How a name has to start to count as a rule. Everything else is a label, which players give to anything. */
    private static final String RULE_MARK = "#";
    private static final Item BASE = Items.ENCHANTED_BOOK;
    private static final Identifier MODEL = Identifier.withDefaultNamespace("knowledge_book");
    private static final CompoundTag MARK = mark();
    /** Rules are read in groups of four lines, one side of a sign, which is how far a trailing underscore reaches. */
    private static final int LINES_PER_SIDE = 4;

    public Ledger {
        items = List.copyOf(items);
    }

    private static CompoundTag mark() {
        CompoundTag mark = new CompoundTag();
        mark.put(KEY, new CompoundTag());
        return mark;
    }

    public static boolean is(ItemStack stack) {
        if (!stack.is(BASE)) {
            return false;
        }
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.matchedBy(MARK);
    }

    /** What a stack that {@link #is} a ledger says. */
    public static Ledger read(ItemStack stack) {
        CompoundTag data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        List<String> items = data.getCompoundOrEmpty(KEY).getListOrEmpty(ITEMS).stream()
                .flatMap(id -> id.asString().stream())
                .distinct()
                .limit(MAX_ITEMS)
                .toList();
        Component name = stack.get(DataComponents.CUSTOM_NAME);
        String written = name == null ? "" : name.getString().strip();
        return new Ledger(items, written.startsWith(RULE_MARK) ? written : "");
    }

    /** Puts another list on a ledger. Its name and whatever else it carries stay. */
    static void write(ItemStack stack, List<String> items) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> {
            CompoundTag ledger = data.getCompoundOrEmpty(KEY).copy();
            ledger.remove(ITEMS);
            if (!items.isEmpty()) {
                ListTag list = new ListTag();
                items.forEach(id -> list.add(StringTag.valueOf(id)));
                ledger.put(ITEMS, list);
            }
            data.put(KEY, ledger);
        });
        describe(stack);
    }

    /** Brings the description up to date, which depends on the settings too. */
    static void describe(ItemStack stack) {
        stack.set(DataComponents.LORE, new ItemLore(LedgerText.description(read(stack).items(), TallyConfig.get().ledgerQuickAdd)));
    }

    /** A new ledger, the same as the recipe gives. */
    public static ItemStack blank() {
        ItemStack ledger = new ItemStack(BASE);
        CustomData.set(DataComponents.CUSTOM_DATA, ledger, MARK);
        ledger.set(DataComponents.ITEM_NAME, Component.literal("Copper Ledger"));
        ledger.set(DataComponents.ITEM_MODEL, MODEL);
        ledger.set(DataComponents.RARITY, Rarity.COMMON);
        ledger.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false);
        describe(ledger);
        return ledger;
    }

    /**
     * The same ledger with nothing on its list and no enchantments, or an empty stack if there is nothing to clear.
     *
     * <p>An anvil puts the enchantments of another book on a ledger, as on any enchanted book. The grindstone pays
     * experience for what its input carries, so they have to come off with the list, or it would pay every time.
     */
    public static ItemStack cleared(ItemStack stack) {
        boolean enchanted = !stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY).isEmpty();
        if (read(stack).items().isEmpty() && !enchanted) {
            return ItemStack.EMPTY;
        }
        ItemStack cleared = stack.copyWithCount(1);
        write(cleared, List.of());
        if (enchanted) {
            cleared.set(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY);
            cleared.set(DataComponents.REPAIR_COST, 0);
        }
        return cleared;
    }

    static String idOf(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    /** The item with this id, or null if there is none any more. */
    public static Item itemOf(String id) {
        Identifier parsed = Identifier.tryParse(id);
        return parsed == null ? null : BuiltInRegistries.ITEM.getOptional(parsed).orElse(null);
    }

    /**
     * The list as text of a sign: ids separated by commas, on as few lines as a rule may be long. An id names its item,
     * which puts ledgers first in the order of chests, and everything signs do with each other holds for ledgers too.
     */
    public List<String> listLines() {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String id : items) {
            // An id longer than a line is none that a sign could name, and no item of the game comes near it.
            if (Identifier.tryParse(id) == null || id.length() >= RuleCompiler.MAX_LINE_LENGTH) {
                continue;
            }
            if (line.length() + id.length() + 1 > RuleCompiler.MAX_LINE_LENGTH) {
                lines.add(line.toString());
                line.setLength(0);
            }
            // The comma at the end keeps an id that ends with an underscore from being joined to the next line.
            line.append(id).append(',');
        }
        if (!line.isEmpty()) {
            lines.add(line.toString());
        }
        return wholeSides(lines);
    }

    /** The name as text of a sign, or nothing if it is no rule. */
    public List<String> ruleLines() {
        return rule.isEmpty() ? List.of() : wholeSides(List.of(rule));
    }

    private static List<String> wholeSides(List<String> lines) {
        List<String> sides = new ArrayList<>(lines);
        while (sides.size() % LINES_PER_SIDE != 0) {
            sides.add("");
        }
        return List.copyOf(sides);
    }
}
