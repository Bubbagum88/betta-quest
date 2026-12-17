package io.github.bubbagum88.questshell.settings;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;

import io.github.bubbagum88.questshell.core.LibraryPrefs;
import io.github.bubbagum88.questshell.core.Storage;
import io.github.bubbagum88.questshell.settings.RootOptions.Option;

/**
 * Library (Personalization): the default filter and sort the Library opens
 * with, and a button to put both back (stock's Library personalization
 * section, port map settings-classes.md). Choosing a default clears the
 * Library's saved choice so it shows next, as stock does ({@link LibraryPrefs}).
 * Option values are the Library's enum names; stock's Shared, Company managed
 * and prototype filters need Meta's accounts and are left out.
 */
final class LibraryPersonalizationSection implements SettingsSection {
    static final Option[] FILTERS = {
        new Option("All", "ALL"), new Option("Meta Quest apps", "META_APPS"),
        new Option("Tutorials", "TUTORIALS"), new Option("Unknown Sources", "SIDELOADED"),
        new Option("VR", "VR"), new Option("2D", "FLAT"), new Option("Store apps", "STORE"),
        new Option("System", "SYSTEM"), new Option("Hidden", "HIDDEN")};
    static final Option[] SORTS = {
        new Option("Recent", "RECENT"), new Option("A - Z", "A_TO_Z"), new Option("Z - A", "Z_TO_A")};

    @Override public String title() { return "Library"; }

    @Override
    public View createView(Context context) {
        SharedPreferences prefs = Storage.prefs(context, LibraryPrefs.PREFS);
        LinearLayout box = Ui.column(context);
        Button reset = new Button(context);
        reset.setText("Reset Library defaults");
        reset.setAllCaps(false);
        Ui.styleButton(reset, false);
        reset.setOnClickListener(v -> {
            prefs.edit().remove(LibraryPrefs.KEY_DEFAULT_FILTER).remove(LibraryPrefs.KEY_DEFAULT_SORT)
                    .remove(LibraryPrefs.KEY_FILTER).remove(LibraryPrefs.KEY_SORT).apply();
            box.removeAllViews();
            fill(context, box, prefs, reset);
        });
        fill(context, box, prefs, reset);
        return box;
    }

    private static void fill(Context context, LinearLayout box, SharedPreferences prefs, Button reset) {
        box.addView(Ui.choice(context, "Default filter", FILTERS,
                RootOptions.indexOf(FILTERS, prefs.getString(LibraryPrefs.KEY_DEFAULT_FILTER, "ALL")),
                value -> prefs.edit().putString(LibraryPrefs.KEY_DEFAULT_FILTER, value)
                        .remove(LibraryPrefs.KEY_FILTER).apply()));
        box.addView(Ui.choice(context, "Default sort", SORTS,
                RootOptions.indexOf(SORTS, prefs.getString(LibraryPrefs.KEY_DEFAULT_SORT, "RECENT")),
                value -> prefs.edit().putString(LibraryPrefs.KEY_DEFAULT_SORT, value)
                        .remove(LibraryPrefs.KEY_SORT).apply()));
        if (reset.getParent() != null) ((LinearLayout) reset.getParent()).removeView(reset);
        box.addView(reset);
    }
}
