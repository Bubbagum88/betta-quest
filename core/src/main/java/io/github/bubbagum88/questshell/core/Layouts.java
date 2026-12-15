package io.github.bubbagum88.questshell.core;

import android.content.Context;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** The layouts Betta ships, and the one the user picked (a separate setting from the theme). */
public final class Layouts {
    public static final String DEFAULT_ID = StackedLayout.ID;
    private static final String PREFS = "layout";
    private static final String KEY = "layout_id";

    private static final List<ShellLayout> ALL = Collections.unmodifiableList(Arrays.<ShellLayout>asList(
            new StackedLayout(), new ClassicLayout(), new NavigatorLayout()));

    private Layouts() {}

    public static List<ShellLayout> all() { return ALL; }

    public static ShellLayout byId(String id) {
        for (ShellLayout l : ALL) if (l.id().equals(id)) return l;
        return ALL.get(0);
    }

    public static ShellLayout current(Context context) {
        return byId(Storage.prefs(context, PREFS).getString(KEY, DEFAULT_ID));
    }

    public static void set(Context context, ShellLayout layout) {
        Storage.prefs(context, PREFS).edit().putString(KEY, layout.id()).apply();
    }
}
