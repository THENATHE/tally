package com.thenathe.tally;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Where exceptions end that come up while Tally does something the game didn't ask for. Let through, one odd chest
 * or a clash with another mod would take the whole server down.
 */
public final class Faults {
    private static final Logger LOGGER = LoggerFactory.getLogger(Tally.ID);
    private static final long NANOS_BETWEEN_REPORTS = 60_000_000_000L;
    private static long lastReport;
    private static int unreported;

    private Faults() {
    }

    /** Logs the fault, at most one a minute, since what goes wrong once tends to go wrong every tick. */
    public static synchronized void report(String doing, RuntimeException fault) {
        long now = System.nanoTime();
        if (lastReport != 0 && now - lastReport < NANOS_BETWEEN_REPORTS) {
            unreported++;
            return;
        }
        LOGGER.error("Something went wrong while {}. The server carries on; please report this. ({} more since the last report)", doing, unreported, fault);
        lastReport = now;
        unreported = 0;
    }
}
