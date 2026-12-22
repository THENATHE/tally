package com.thenathe.tally.rules;

/**
 * How closely a rule describes an item. Naming the item itself comes first; after that the rule that matches fewer
 * items wins, whether it is made of words, tags or a group. A rule can therefore never lose to one that covers
 * everything it covers and more.
 *
 * @param breadth how many items the rule matches
 */
public record Specificity(Tier tier, int breadth) implements Comparable<Specificity> {
    /** From vague to exact. */
    public enum Tier {
        /** The catch-all {@code *}, and signs that only list exclusions. */
        ANYTHING,
        /** The place for what no other chest has or asks for, {@code #Dump}. */
        DUMP,
        /** Words, tags and groups. */
        MATCHING,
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
}
