package io.github.bubbagum88.questshell.core;

/**
 * The Library's saved sort and filter, and the defaults Settings > Library
 * sets. Stock's rule (read from its defaults helper): choosing a default also
 * clears the saved choice, so the default is what shows next; after that the
 * user's own picks in the Library are saved as usual. Values are the names of
 * the Library's sort and filter enums.
 */
public final class LibraryPrefs {
    private LibraryPrefs() {}

    public static final String PREFS = "library";
    public static final String KEY_SORT = "sort";
    public static final String KEY_FILTER = "filter";
    public static final String KEY_DEFAULT_SORT = "default_sort";
    public static final String KEY_DEFAULT_FILTER = "default_filter";

    /** The saved choice if there is one, else the default, else {@code fallback}. */
    public static String resolve(String saved, String preferredDefault, String fallback) {
        if (saved != null) return saved;
        return preferredDefault != null ? preferredDefault : fallback;
    }
}
