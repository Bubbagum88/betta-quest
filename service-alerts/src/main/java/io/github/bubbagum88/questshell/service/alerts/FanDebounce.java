package io.github.bubbagum88.questshell.service.alerts;

/**
 * Stock's fan monitor rule, for whatever reads the fan on our image: a fault
 * counts only after it is reported three times in a row (two retries), a
 * change is announced once, and each new fault adds to the warning count
 * (the alert shows only for the first, AlertRules). Pure.
 */
final class FanDebounce {
    static final int RETRIES = 2;

    /** The sticky broadcast to send: malfunctioning and the warning count. */
    static final class Report {
        final boolean malfunctioning;
        final long warnCount;

        Report(boolean malfunctioning, long warnCount) {
            this.malfunctioning = malfunctioning;
            this.warnCount = warnCount;
        }
    }

    private boolean malfunction;
    private int retries;
    private long failures;

    /** One reading; a report when the announced state changes, else null. */
    synchronized Report update(boolean faulty) {
        if (faulty && retries < RETRIES) {
            retries++;
            return null;
        }
        if (faulty == malfunction) return null;
        if (!faulty) retries = 0;
        malfunction = faulty;
        if (malfunction) failures++;
        return new Report(malfunction, failures);
    }

    synchronized boolean malfunctioning() { return malfunction; }
    synchronized long failures() { return failures; }
}
