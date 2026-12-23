package com.thenathe.tally.planning;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.thenathe.tally.rules.Specificity;
import com.thenathe.tally.rules.Specificity.Tier;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;

class DestinationRankingTest {
    private static DestinationOption<String> signed(String name, Tier tier, int breadth, boolean holds, int room, double distance) {
        return new DestinationOption<>(name, true, tier == null ? null : new Specificity(tier, breadth), holds, false, room, distance);
    }

    private static DestinationOption<String> unsigned(String name, boolean holds, boolean empty, int room, double distance) {
        return new DestinationOption<>(name, false, null, holds, empty, room, distance);
    }

    @SafeVarargs
    private static List<String> order(DestinationOption<String>... options) {
        return DestinationRanking.rank(List.of(options), Comparator.naturalOrder()).stream().map(DestinationOption::storage).toList();
    }

    @Test
    void theWholeOrder() {
        assertEquals(List.of("exact", "unsigned with item", "narrow", "broad", "dump", "catch-all", "empty"), order(
                unsigned("empty", false, true, 64, 1),
                signed("catch-all", Tier.ANYTHING, 1500, true, 64, 1),
                signed("dump", Tier.DUMP, 1500, true, 64, 1),
                signed("broad", Tier.MATCHING, 30, true, 64, 1),
                signed("narrow", Tier.MATCHING, 2, false, 64, 1),
                unsigned("unsigned with item", true, false, 64, 1),
                signed("exact", Tier.EXACT, 1, false, 64, 900)));
    }

    @Test
    void fullChestsFallThrough() {
        assertEquals(List.of("spruce", "overflow"), order(
                signed("spruce logs", Tier.EXACT, 1, true, 0, 1),
                signed("overflow", Tier.ANYTHING, 1500, false, 64, 1),
                signed("spruce", Tier.MATCHING, 30, false, 12, 1)));
    }

    @Test
    void theDumpComesAfterAChestThatHasTheItemEvenIfNoSignAsksForIt() {
        assertEquals(List.of("unsigned with item", "dump with item", "near dump", "far dump", "catch-all", "empty"), order(
                unsigned("empty", false, true, 64, 1),
                signed("catch-all", Tier.ANYTHING, 1500, true, 64, 1),
                signed("far dump", Tier.DUMP, 1500, false, 64, 400),
                signed("near dump", Tier.DUMP, 1500, false, 64, 100),
                signed("dump with item", Tier.DUMP, 1500, true, 64, 900),
                unsigned("unsigned with item", true, false, 64, 2000),
                signed("planks", null, 0, false, 64, 1)));
    }

    @Test
    void aFullDumpPassesItemsOn() {
        assertEquals(List.of("catch-all", "empty"), order(
                unsigned("empty", false, true, 64, 1),
                signed("catch-all", Tier.ANYTHING, 1500, true, 64, 1),
                signed("dump", Tier.DUMP, 1500, true, 0, 1)));
    }

    @Test
    void chestsThatRefuseTheItemAreLeftOut() {
        assertEquals(List.of(), order(
                signed("planks", null, 0, true, 64, 1),
                unsigned("other things", false, false, 64, 1)));
    }

    @Test
    void fewerItemsWin() {
        assertEquals(List.of("small", "large"), order(
                signed("large", Tier.MATCHING, 200, true, 64, 1),
                signed("small", Tier.MATCHING, 20, false, 64, 900)));
    }

    @Test
    void equalsGoToTheChestThatHasItThenTheNearest() {
        assertEquals(List.of("has it", "near", "far"), order(
                signed("far", Tier.MATCHING, 20, false, 64, 50),
                signed("near", Tier.MATCHING, 20, false, 64, 5),
                signed("has it", Tier.MATCHING, 20, true, 64, 90)));
        assertEquals(List.of("near", "far"), order(unsigned("far", true, false, 64, 9), unsigned("near", true, false, 1, 4)));
    }

    /** Two chests on either side of the copper chest, whichever way round the index happens to list them. */
    @Test
    void equalChestsAlwaysComeInTheSameOrder() {
        DestinationOption<String> left = signed("left", Tier.MATCHING, 18, false, 64, 9);
        DestinationOption<String> right = signed("right", Tier.MATCHING, 18, false, 64, 9);
        assertEquals(List.of("left", "right"), order(left, right));
        assertEquals(List.of("left", "right"), order(right, left));
        assertEquals(List.of("right", "left"), order(left, signed("right", Tier.MATCHING, 18, true, 64, 400)), "holding the item comes first");
        assertEquals(List.of("right", "left"), order(left, signed("right", Tier.MATCHING, 17, false, 64, 400)), "and a narrower rule before that");
    }
}
