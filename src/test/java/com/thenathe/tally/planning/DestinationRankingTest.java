package com.thenathe.tally.planning;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.thenathe.tally.rules.Specificity;
import com.thenathe.tally.rules.Specificity.Tier;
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
        return DestinationRanking.rank(List.of(options)).stream().map(DestinationOption::storage).toList();
    }

    @Test
    void theWholeOrder() {
        assertEquals(List.of("exact", "unsigned with item", "narrow", "broad", "alias", "catch-all", "empty"), order(
                unsigned("empty", false, true, 64, 1),
                signed("catch-all", Tier.ANYTHING, 1500, true, 64, 1),
                signed("alias", Tier.ALIAS, 40, true, 64, 1),
                signed("broad", Tier.BROAD, 30, true, 64, 1),
                signed("narrow", Tier.NARROW, 2, false, 64, 1),
                unsigned("unsigned with item", true, false, 64, 1),
                signed("exact", Tier.EXACT, 1, false, 64, 900)));
    }

    @Test
    void fullChestsFallThrough() {
        assertEquals(List.of("spruce", "overflow"), order(
                signed("spruce logs", Tier.EXACT, 1, true, 0, 1),
                signed("overflow", Tier.ANYTHING, 1500, false, 64, 1),
                signed("spruce", Tier.BROAD, 30, false, 12, 1)));
    }

    @Test
    void chestsThatRefuseTheItemAreLeftOut() {
        assertEquals(List.of(), order(
                signed("planks", null, 0, true, 64, 1),
                unsigned("other things", false, false, 64, 1)));
    }

    @Test
    void fewerItemsWinInsideATier() {
        assertEquals(List.of("small", "large"), order(
                signed("large", Tier.BROAD, 200, true, 64, 1),
                signed("small", Tier.BROAD, 20, false, 64, 900)));
    }

    @Test
    void equalsGoToTheChestThatHasItThenTheNearest() {
        assertEquals(List.of("has it", "near", "far"), order(
                signed("far", Tier.BROAD, 20, false, 64, 50),
                signed("near", Tier.BROAD, 20, false, 64, 5),
                signed("has it", Tier.BROAD, 20, true, 64, 90)));
        assertEquals(List.of("near", "far"), order(unsigned("far", true, false, 64, 9), unsigned("near", true, false, 1, 4)));
    }
}
