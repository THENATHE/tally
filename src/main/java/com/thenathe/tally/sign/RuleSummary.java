package com.thenathe.tally.sign;

import com.thenathe.tally.rules.ChestRule;
import com.thenathe.tally.rules.Specificity;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.Item;

/** Says in plain words what a chest accepts. Item names are sent as translation keys, so players read them in their language. */
public final class RuleSummary {
    private RuleSummary() {
    }

    /** "Spruce Log, Stripped Spruce Log, Spruce Planks +12 more", the most specifically asked for first. */
    public static MutableComponent describe(ChestRule<Item> rule, int namesShown) {
        List<Item> named = rule.accepted().entrySet().stream()
                .filter(entry -> entry.getValue().tier().compareTo(Specificity.Tier.DUMP) > 0)
                .sorted(Map.Entry.<Item, Specificity>comparingByValue().reversed()
                        .thenComparing(entry -> BuiltInRegistries.ITEM.getKey(entry.getKey()).getPath().length())
                        .thenComparing(entry -> BuiltInRegistries.ITEM.getKey(entry.getKey()), Comparator.naturalOrder()))
                .map(Map.Entry::getKey)
                .toList();
        MutableComponent text = Component.empty();
        for (int index = 0; index < Math.min(namesShown, named.size()); index++) {
            if (index > 0) {
                text.append(", ");
            }
            text.append(name(named.get(index)));
        }
        if (named.size() > namesShown) {
            text.append(" +" + (named.size() - namesShown) + " more");
        }
        if (rule.isDump()) {
            text.append(named.isEmpty() ? "whatever no other chest has or asks for" : ", and whatever no other chest has or asks for");
        } else if (rule.hasCatchAll()) {
            text.append(named.isEmpty() ? "whatever has no better chest" : ", and whatever has no better chest");
        } else if (named.isEmpty()) {
            text.append("nothing");
        }
        return text;
    }

    public static Component name(Item item) {
        return item.getName(item.getDefaultInstance());
    }
}
