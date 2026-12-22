package com.thenathe.tally.rules;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * What a chest accepts: the union of every line on its signs, minus its exclusions.
 *
 * @param accepted each accepted item with the specificity of the best line that matches it
 * @param lines    the text the rule was made from
 * @param statuses what became of each line
 */
public record ChestRule<T>(Map<T, Specificity> accepted, List<String> lines, List<LineStatus> statuses) {
    public ChestRule {
        accepted = Collections.unmodifiableMap(accepted);
        lines = List.copyOf(lines);
        statuses = List.copyOf(statuses);
    }

    /** False for blank signs and plain labels: the chest then behaves as if it had no sign. */
    public boolean isRule() {
        return statuses.contains(LineStatus.UNDERSTOOD);
    }

    /** How specifically the chest asks for this item, or null if it doesn't accept it. */
    public Specificity specificityOf(T item) {
        return accepted.get(item);
    }

    /** Whether something is accepted only because of a catch-all. */
    public boolean hasCatchAll() {
        return hasTier(Specificity.Tier.ANYTHING);
    }

    /** Whether the chest is a place for what no other chest has or asks for. */
    public boolean isDump() {
        return hasTier(Specificity.Tier.DUMP);
    }

    private boolean hasTier(Specificity.Tier tier) {
        return accepted.values().stream().anyMatch(specificity -> specificity.tier() == tier);
    }
}
