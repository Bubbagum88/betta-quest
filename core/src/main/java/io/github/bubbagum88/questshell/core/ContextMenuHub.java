package io.github.bubbagum88.questshell.core;

import android.graphics.drawable.Drawable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Holds the active menu shown by the 3D Context Menu panel. */
public final class ContextMenuHub {
    public static final class Item {
        public final String label;
        public final VrButtons.Style style;
        public final boolean closeOnClick;
        public final Runnable action;

        public Item(String label, VrButtons.Style style, boolean closeOnClick, Runnable action) {
            this.label = label;
            this.style = style;
            this.closeOnClick = closeOnClick;
            this.action = action;
        }
    }

    public static final class Menu {
        public final String title;
        public final String subtitle;
        public final Drawable icon;
        public final AppEntry app;
        public final List<Item> items;

        public Menu(String title, String subtitle, Drawable icon, AppEntry app, List<Item> items) {
            this.title = title;
            this.subtitle = subtitle;
            this.icon = icon;
            this.app = app;
            this.items = items == null ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(items));
        }
    }

    private static final CopyOnWriteArrayList<Runnable> WATCHERS = new CopyOnWriteArrayList<>();
    private static volatile Menu current;

    private ContextMenuHub() {}

    public static void show(Menu menu) {
        current = menu;
        notifyWatchers();
    }

    public static void showApp(AppEntry app) {
        if (app == null) return;
        String sub = (app.vr ? "VR" : "2D")
                + (app.versionName != null && !app.versionName.isEmpty() ? "  •  v" + app.versionName : "");
        show(new Menu(app.label, sub, app.icon, app, null));
    }

    public static Menu current() {
        return current;
    }

    public static void clear() {
        current = null;
        notifyWatchers();
    }

    public static void watch(Runnable r) {
        WATCHERS.addIfAbsent(r);
    }

    public static void unwatch(Runnable r) {
        WATCHERS.remove(r);
    }

    private static void notifyWatchers() {
        for (Runnable r : WATCHERS) r.run();
    }
}
