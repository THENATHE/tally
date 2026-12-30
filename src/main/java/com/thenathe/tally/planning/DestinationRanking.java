package com.thenathe.tally.planning;

import com.thenathe.tally.rules.Specificity;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/**
 * Where an item goes, best first:
 * <ol>
 *   <li>a chest whose sign names exactly this item, or with a ledger that lists it;</li>
 *   <li>a chest without a rule that already holds the item, as in vanilla;</li>
 *   <li>the other signed chests, the most specific rule first, down to dumps and then the catch-all;</li>
 *   <li>an empty chest without a rule, as in vanilla.</li>
 * </ol>
 * Chests without room drop out, so items fall through to the next best chest when one is full. Between equals, a
 * chest that already holds the item wins, then the nearest. Chests just as far away are told apart by the caller.
 */
public final class DestinationRanking {
    private static final int EXACT_SIGN = 3;
    private static final int UNSIGNED_WITH_ITEM = 2;
    private static final int OTHER_SIGN = 1;
    private static final int UNSIGNED_EMPTY = 0;
    private static final int NOT_ALLOWED = -1;

    private DestinationRanking() {
    }

    /** @param inEveryOtherWayEqual settles what is left, so that the same chests always give the same order */
    public static <S> List<DestinationOption<S>> rank(Collection<DestinationOption<S>> options, Comparator<S> inEveryOtherWayEqual) {
        Comparator<DestinationOption<S>> worstFirst = Comparator.<DestinationOption<S>>comparingInt(DestinationRanking::group)
                .thenComparing(DestinationOption::match, Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(DestinationOption::holdsItem);
        return options.stream()
                .filter(option -> option.room() > 0 && group(option) != NOT_ALLOWED)
                .sorted(worstFirst.reversed().thenComparingDouble(DestinationOption::distance)
                        .thenComparing(DestinationOption::storage, inEveryOtherWayEqual))
                .toList();
    }

    private static int group(DestinationOption<?> option) {
        if (option.signed()) {
            if (option.match() == null) {
                return NOT_ALLOWED;
            }
            return option.match().tier() == Specificity.Tier.EXACT ? EXACT_SIGN : OTHER_SIGN;
        }
        if (option.holdsItem()) {
            return UNSIGNED_WITH_ITEM;
        }
        return option.empty() ? UNSIGNED_EMPTY : NOT_ALLOWED;
    }
}
