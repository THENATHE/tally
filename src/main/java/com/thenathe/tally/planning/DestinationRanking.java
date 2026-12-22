package com.thenathe.tally.planning;

import com.thenathe.tally.rules.Specificity;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/**
 * Where an item goes, best first:
 * <ol>
 *   <li>a chest whose sign names exactly this item;</li>
 *   <li>a dump, if no sign asks for the item by name, word, tag or group;</li>
 *   <li>a chest without a rule that already holds the item, as in vanilla;</li>
 *   <li>the other signed chests, the most specific rule first, down to dumps and then the catch-all;</li>
 *   <li>an empty chest without a rule, as in vanilla.</li>
 * </ol>
 * Chests without room drop out, so items fall through to the next best chest when one is full. Between equals, a
 * chest that already holds the item wins, then the nearest.
 */
public final class DestinationRanking {
    private static final int EXACT_SIGN = 4;
    private static final int DUMP_FOR_UNASKED = 3;
    private static final int UNSIGNED_WITH_ITEM = 2;
    private static final int OTHER_SIGN = 1;
    private static final int UNSIGNED_EMPTY = 0;
    private static final int NOT_ALLOWED = -1;

    private DestinationRanking() {
    }

    public static <S> List<DestinationOption<S>> rank(Collection<DestinationOption<S>> options) {
        // Full chests count here: when the chest that asks for an item is full, the item is still not one for the dump first.
        boolean asked = options.stream().anyMatch(DestinationRanking::asksForItem);
        Comparator<DestinationOption<S>> worstFirst = Comparator.<DestinationOption<S>>comparingInt(option -> group(option, asked))
                .thenComparing(DestinationOption::match, Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(DestinationOption::holdsItem);
        return options.stream()
                .filter(option -> option.room() > 0 && group(option, asked) != NOT_ALLOWED)
                .sorted(worstFirst.reversed().thenComparingDouble(DestinationOption::distance))
                .toList();
    }

    private static boolean asksForItem(DestinationOption<?> option) {
        return option.signed() && option.match() != null && option.match().tier().compareTo(Specificity.Tier.DUMP) > 0;
    }

    private static int group(DestinationOption<?> option, boolean asked) {
        if (option.signed()) {
            if (option.match() == null) {
                return NOT_ALLOWED;
            }
            return switch (option.match().tier()) {
                case EXACT -> EXACT_SIGN;
                case DUMP -> asked ? OTHER_SIGN : DUMP_FOR_UNASKED;
                case MATCHING, ANYTHING -> OTHER_SIGN;
            };
        }
        if (option.holdsItem()) {
            return UNSIGNED_WITH_ITEM;
        }
        return option.empty() ? UNSIGNED_EMPTY : NOT_ALLOWED;
    }
}
