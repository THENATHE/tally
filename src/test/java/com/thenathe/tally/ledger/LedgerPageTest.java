package com.thenathe.tally.ledger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import org.junit.jupiter.api.Test;

class LedgerPageTest {
    @Test
    void entriesStandInOrder() {
        LedgerPage page = new LedgerPage(9);
        page.show(List.of("a", "b"));
        assertEquals("a", page.at(0));
        assertEquals("b", page.at(1));
        assertNull(page.at(2));
    }

    @Test
    void aRemovedEntryLeavesAGapThatTheNextNewOneFills() {
        LedgerPage page = new LedgerPage(9);
        page.show(List.of("a", "b", "c"));
        page.show(List.of("b", "c"));
        assertNull(page.at(0));
        assertEquals("b", page.at(1));
        page.show(List.of("b", "c", "d"));
        assertEquals("d", page.at(0));
        assertEquals("c", page.at(2));
        assertNull(page.at(3));
    }

    @Test
    void moreEntriesThanSlotsAreLeftOut() {
        LedgerPage page = new LedgerPage(2);
        page.show(List.of("a", "b", "c"));
        assertEquals("b", page.at(1));
        page.show(List.of("b", "c"));
        assertEquals("c", page.at(0));
    }
}
