package io.github.bubbagum88.questshell.core;

import android.content.Context;
import android.content.SharedPreferences;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import io.github.bubbagum88.questshell.core.services.AppLocks;

/**
 * App lock (spec 57): an app marked locked starts only after the device lock
 * is entered, and locking or unlocking asks for it too. The list lives in
 * Betta's own preferences (spec 57 leaves open whether a non-Meta caller may
 * write VrShell's own keys, so Betta enforces it at its own launch step).
 * Asking for the device lock is the platform's job, supplied by the app
 * through {@link #setPrompt}; with none, nothing can be locked or unlocked.
 * When the app lock service runs ({@link AppLocks}, docs/SERVICE-APPLOCK.md),
 * the list and the master switch live there under stock's key names instead,
 * and a list saved here before is moved over once.
 */
public final class AppLock {
    /** Asks the user for the device lock; calls {@code confirmed} on success only. */
    public interface Prompt {
        void ask(Context context, String title, Runnable confirmed);
        /** Whether a device lock is set at all (nothing is locked without one). */
        boolean deviceLockSet(Context context);
    }

    private static final String FILE = "applock";
    private static final String KEY = "packages";
    private static final CopyOnWriteArrayList<Runnable> LISTENERS = new CopyOnWriteArrayList<>();
    private static volatile Prompt prompt;

    private final SharedPreferences prefs;
    private final Context context;

    public AppLock(Context context) {
        this.context = context;
        prefs = Storage.prefs(context, FILE);
        AppLocks service = AppLocks.Holder.get();
        if (service != null && prefs.contains(KEY)) {
            for (String pkg : ownList()) service.setLocked(pkg, true);
            prefs.edit().remove(KEY).apply();
        }
    }

    public static void setPrompt(Prompt p) { prompt = p; }
    public static void watch(Runnable listener) { LISTENERS.addIfAbsent(listener); }
    public static void unwatch(Runnable listener) { LISTENERS.remove(listener); }

    public List<String> list() {
        AppLocks service = AppLocks.Holder.get();
        return service != null ? service.lockedPackages() : ownList();
    }

    private List<String> ownList() {
        List<String> out = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(prefs.getString(KEY, "[]"));
            for (int i = 0; i < array.length(); i++) out.add(array.getString(i));
        } catch (JSONException e) {
            // A broken list is treated as empty; the next save replaces it.
        }
        return out;
    }

    /** Locked only when it is on the list and a device lock is actually set. */
    public boolean isLocked(String pkg) {
        Prompt p = prompt;
        if (p == null) return false;
        AppLocks service = AppLocks.Holder.get();
        if (service != null) return service.isLocked(pkg, p.deviceLockSet(context));
        return list().contains(pkg) && p.deviceLockSet(context);
    }

    /** Whether the menu can offer Lock/Unlock here at all. */
    public boolean available() {
        return prompt != null;
    }

    /** Pure list edit, kept apart so it can be tested without Android. */
    static List<String> with(List<String> list, String pkg, boolean locked) {
        Set<String> set = new LinkedHashSet<>(list);
        if (locked) set.add(pkg); else set.remove(pkg);
        return new ArrayList<>(set);
    }

    /** Pure list edit for several apps at once; order kept, each added once. */
    static List<String> withAll(List<String> list, List<String> pkgs, boolean locked) {
        List<String> out = list;
        for (String pkg : pkgs) out = with(out, pkg, locked);
        return out;
    }

    /** Lock or unlock {@code app} after the device lock is entered. */
    public void setLocked(AppEntry app, boolean locked) {
        setLocked(java.util.Collections.singletonList(app), locked);
    }

    /**
     * Lock or unlock several apps behind one device-lock entry (stock's Settings bulk
     * Lock / Unlock, port map settings-classes.md, app lock rows). Nothing changes unless
     * the entry is correct.
     */
    public void setLocked(List<AppEntry> apps, boolean locked) {
        if (apps.isEmpty()) return;
        Prompt p = prompt;
        if (p == null) {
            Toast.makeText(context, "No device lock is available here.", Toast.LENGTH_LONG).show();
            return;
        }
        if (locked && !p.deviceLockSet(context)) {
            Toast.makeText(context, "Set a device lock first; without one nothing can be locked.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        String what = apps.size() == 1 ? apps.get(0).label : apps.size() + " apps";
        p.ask(context, (locked ? "Lock " : "Unlock ") + what, () -> {
            List<String> pkgs = new ArrayList<>();
            for (AppEntry app : apps) pkgs.add(app.packageName);
            AppLocks service = AppLocks.Holder.get();
            if (service != null) {
                for (String pkg : pkgs) service.setLocked(pkg, locked);
            } else {
                prefs.edit().putString(KEY, new JSONArray(withAll(list(), pkgs, locked)).toString()).apply();
            }
            Toast.makeText(context, what + (locked ? (apps.size() == 1 ? " is locked" : " are locked")
                    : (apps.size() == 1 ? " is unlocked" : " are unlocked")), Toast.LENGTH_SHORT).show();
            for (Runnable r : LISTENERS) r.run();
        });
    }

    /** Runs {@code launch} at once if the app is not locked, else after the device lock. */
    public void gate(AppEntry app, Runnable launch) {
        if (!isLocked(app.packageName)) {
            launch.run();
            return;
        }
        AppLocks service = AppLocks.Holder.get();
        if (service != null) service.setLaunching(app.packageName);
        prompt.ask(context, "Open " + app.label, launch);
    }
}
