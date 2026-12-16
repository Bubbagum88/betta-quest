package io.github.bubbagum88.questshell.settings;

/**
 * Which page a plain "open Settings" shows (quest1-DECOMP spec 59 section 5,
 * read from the decompiled panel): the section the user last had open, if it
 * was opened less than an hour ago, otherwise the grid. Reopening it this way
 * refreshes its time; opening a section remembers it and the time; going to
 * the grid forgets both. Pure, so it is tested without a device; the feature
 * keeps {@link #path} and {@link #at} in its preferences.
 */
final class SettingsReopen {
    static final long WINDOW_MS = 60L * 60L * 1000L;

    /** The remembered section's link path, or null for none. */
    String path;
    /** When it was last opened, ms. */
    long at;

    SettingsReopen(String path, long at) {
        this.path = path;
        this.at = at;
    }

    /** What a plain open shows at {@code now}: the remembered path, or null for the grid. */
    String start(long now) {
        if (path == null || path.isEmpty() || now - at >= WINDOW_MS || now < at) {
            forget();
            return null;
        }
        at = now;
        return path;
    }

    void opened(String sectionPath, long now) {
        path = sectionPath;
        at = now;
    }

    void forget() {
        path = null;
        at = 0;
    }
}
