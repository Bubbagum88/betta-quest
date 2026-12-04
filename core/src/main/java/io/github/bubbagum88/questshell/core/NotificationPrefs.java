package io.github.bubbagum88.questshell.core;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Set;

/**
 * The user's toast rules (spec 13, our changes): toasts on or off, the toast
 * sound on or off, and apps whose notifications never toast (they are still
 * listed). Kept in Betta's own preferences; Settings changes them and the
 * notifications feature reads them.
 */
public final class NotificationPrefs {
    private static final String FILE = "notifications";
    private static final String KEY_TOASTS = "toasts";
    private static final String KEY_SOUND = "sound";
    private static final String KEY_MUTED = "muted_apps";
    private final SharedPreferences prefs;

    public NotificationPrefs(Context context) {
        prefs = Storage.prefs(context, FILE);
    }

    public boolean toasts() { return prefs.getBoolean(KEY_TOASTS, true); }

    public void setToasts(boolean on) { prefs.edit().putBoolean(KEY_TOASTS, on).apply(); }

    public boolean sound() { return prefs.getBoolean(KEY_SOUND, true); }

    public void setSound(boolean on) { prefs.edit().putBoolean(KEY_SOUND, on).apply(); }

    public boolean muted(String pkg) { return muted().contains(pkg); }

    public void setMuted(String pkg, boolean mute) {
        Set<String> set = muted();
        if (mute) set.add(pkg); else set.remove(pkg);
        prefs.edit().putStringSet(KEY_MUTED, set).apply();
    }

    private Set<String> muted() {
        // A copy: Android's returned set must not be changed in place.
        return new HashSet<>(prefs.getStringSet(KEY_MUTED, new HashSet<>()));
    }
}
