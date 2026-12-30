package com.thenathe.tally.ledger;

import java.util.Arrays;
import java.util.List;

/**
 * Which slot of the screen shows which entry. An entry keeps its slot for as long as the screen is open, and one that is
 * removed leaves a gap: if the others moved up, the second half of a double-click would remove the next one too.
 */
final class LedgerPage {
    private final String[] slots;

    LedgerPage(int size) {
        slots = new String[size];
    }

    /** Takes over the list as it is now. New entries fill the first gaps. */
    void show(List<String> items) {
        for (int slot = 0; slot < slots.length; slot++) {
            if (slots[slot] != null && !items.contains(slots[slot])) {
                slots[slot] = null;
            }
        }
        List<String> shown = Arrays.asList(slots);
        for (String id : items) {
            int gap = shown.indexOf(null);
            if (gap >= 0 && !shown.contains(id)) {
                slots[gap] = id;
            }
        }
    }

    /** The entry in this slot, or null. */
    String at(int slot) {
        return slots[slot];
    }
}
