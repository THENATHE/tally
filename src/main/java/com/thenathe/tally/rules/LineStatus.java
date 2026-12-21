package com.thenathe.tally.rules;

/** What became of one line of a sign. */
public enum LineStatus {
    BLANK,
    UNDERSTOOD,
    /** At least one of the line's rules matches no item, tag or alias. */
    NOT_UNDERSTOOD
}
