package com.thenathe.tally.rules;

/**
 * How closely a rule describes an item. A better tier always wins; inside a tier the rule that matches fewer items
 * wins, so a rule can never lose to one that covers everything it covers and more.
 *
 * @param breadth how many items the rule matches
 */
public record Specificity(Tier tier, int breadth) implements Comparable<Specificity> {
    /** From vague to exact. */
    public enum Tier {
        /** The catch-all {@code *}, and signs that only list exclusions. */
        ANYTHING,
        /** A single word from the alias table, such as {@code food}. */
        ALIAS,
        /** A single word of the item's id or name, or a tag with many items. */
        BROAD,
        /** Several words or tags that all apply, or a tag with few items. */
        NARROW,
        /** The rule names this very item. */
        EXACT
    }

    public static final Specificity EXACT = new Specificity(Tier.EXACT, 1);

    /** Positive when this one is the more specific. */
    @Override
    public int compareTo(Specificity other) {
        int byTier = tier.compareTo(other.tier);
        return byTier != 0 ? byTier : Integer.compare(other.breadth, breadth);
    }

    public static Specificity better(Specificity first, Specificity second) {
        return first.compareTo(second) >= 0 ? first : second;
    }
}
