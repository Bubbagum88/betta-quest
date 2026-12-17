package io.github.bubbagum88.questshell.settings;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.Switch;

import io.github.bubbagum88.questshell.core.AppEntry;
import io.github.bubbagum88.questshell.core.AppLock;
import io.github.bubbagum88.questshell.core.Catalog;
import io.github.bubbagum88.questshell.core.Storage;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Apps > App locks, as the stock Settings app lock section lays it out (port map
 * settings-classes.md, app lock rows; v50): a filter (All, Locked, Unlocked, kept between
 * visits) with a Select all / Deselect all button, then one row per app, most recently used
 * first, with a box to select it and a lock switch. Each switch and the bulk Lock / Unlock
 * bar ask for the device lock first (core {@link AppLock}); nothing changes if that is
 * cancelled. State lives in service-applock under stock's key names
 * (docs/SERVICE-APPLOCK.md). Stock's age-rating filters are left out: no rating data.
 */
final class AppLocksSection implements SettingsSection {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final String PREFS = "settings_applock";
    private static final String FILTER = "app_lock_filter";

    @Override public String title() { return "App locks"; }

    @Override
    public View createView(Context context) {
        LinearLayout box = Ui.column(context);
        box.addView(Ui.text(context, "Loading apps..."));
        Context app = context.getApplicationContext();
        Set<String> selected = new LinkedHashSet<>();
        Map<String, AppEntry> apps = new LinkedHashMap<>();
        Map<String, Long> lastUsed = new HashMap<>();
        Runnable redraw = () -> MAIN.post(() -> show(context, box, apps, lastUsed, selected));
        new Thread(() -> {
            // Stock leaves hidden apps off this page.
            for (AppEntry entry : Catalog.load(app)) {
                if (entry.hidden) continue;
                apps.put(entry.packageName, entry);
                lastUsed.put(entry.packageName, entry.lastUsed);
            }
            MAIN.post(() -> show(context, box, apps, lastUsed, selected));
        }, "settings-applock").start();
        // Redraw after a lock change from here or anywhere else; stop when the page goes away.
        box.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) { AppLock.watch(redraw); }
            @Override public void onViewDetachedFromWindow(View v) { AppLock.unwatch(redraw); }
        });
        return box;
    }

    private static void show(Context context, LinearLayout box, Map<String, AppEntry> apps,
                             Map<String, Long> lastUsed, Set<String> selected) {
        box.removeAllViews();
        AppLock lock = new AppLock(context);
        if (!lock.available()) {
            box.addView(Ui.text(context, "App lock needs Betta's device lock prompt, which this build doesn't have."));
            return;
        }
        SharedPreferences prefs = Storage.prefs(context, PREFS);
        AppLockList.Filter filter = AppLockList.Filter.of(prefs.getString(FILTER, ""));
        Set<String> locked = new LinkedHashSet<>();
        for (String pkg : apps.keySet()) if (lock.isLocked(pkg)) locked.add(pkg);
        List<String> shown = AppLockList.shown(new ArrayList<>(apps.keySet()), locked, filter, lastUsed);
        selected.retainAll(shown);

        // Toolbar row: filter, then Select all / Deselect all.
        AppLockList.Filter[] filters = AppLockList.Filter.values();
        RootOptions.Option[] options = new RootOptions.Option[filters.length];
        for (int i = 0; i < filters.length; i++) options[i] = new RootOptions.Option(filters[i].label, filters[i].name());
        LinearLayout toolbar = new LinearLayout(context);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.addView(Ui.choice(context, "Show", options, filter.ordinal(), picked -> {
            prefs.edit().putString(FILTER, picked).apply();
            selected.clear();
            show(context, box, apps, lastUsed, selected);
        }), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Button all = new Button(context);
        all.setAllCaps(false);
        all.setText(AppLockList.selectButton(shown, selected));
        all.setEnabled(!shown.isEmpty());
        all.setOnClickListener(v -> {
            if (AppLockList.allSelected(shown, selected)) selected.clear(); else selected.addAll(shown);
            show(context, box, apps, lastUsed, selected);
        });
        toolbar.addView(all);
        box.addView(toolbar);

        if (!selected.isEmpty()) box.addView(bulkBar(context, box, apps, lastUsed, selected, lock));
        if (shown.isEmpty()) {
            box.addView(Ui.text(context, filter == AppLockList.Filter.LOCKED ? "No locked apps." : "No apps to show."));
            return;
        }
        for (String pkg : shown) {
            AppEntry entry = apps.get(pkg);
            LinearLayout row = new LinearLayout(context);
            row.setGravity(Gravity.CENTER_VERTICAL);
            CheckBox pick = new CheckBox(context);
            pick.setChecked(selected.contains(pkg));
            pick.setContentDescription("Select " + entry.label);
            pick.setOnCheckedChangeListener((v, on) -> {
                boolean changed = on ? selected.add(pkg) : selected.remove(pkg);
                if (changed) show(context, box, apps, lastUsed, selected);
            });
            row.addView(pick);
            Switch toggle = Ui.toggle(context, entry.label, locked.contains(pkg), on -> {
                lock.setLocked(entry, on);
                // Show the real state again until the device lock is entered; the watcher
                // redraws once it is.
                MAIN.post(() -> show(context, box, apps, lastUsed, selected));
            });
            row.addView(toggle, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            box.addView(row);
        }
    }

    /** Stock's multi-select bar: "N selected" with Unlock and Lock for all of them at once. */
    private static View bulkBar(Context context, LinearLayout box, Map<String, AppEntry> apps,
                                Map<String, Long> lastUsed, Set<String> selected, AppLock lock) {
        LinearLayout bar = new LinearLayout(context);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.TextView count = Ui.text(context, selected.size() + " selected");
        count.setTextIsSelectable(false);
        bar.addView(count, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        for (boolean locking : new boolean[]{false, true}) {
            Button b = new Button(context);
            b.setAllCaps(false);
            b.setText(locking ? "Lock" : "Unlock");
            b.setOnClickListener(v -> {
                List<AppEntry> chosen = new ArrayList<>();
                for (String pkg : selected) chosen.add(apps.get(pkg));
                selected.clear();
                lock.setLocked(chosen, locking);
                show(context, box, apps, lastUsed, selected);
            });
            bar.addView(b);
        }
        return bar;
    }
}
