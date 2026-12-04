package io.github.bubbagum88.questshell.library;

import android.content.Context;
import android.content.SharedPreferences;

import io.github.bubbagum88.questshell.core.Storage;

import java.util.Collection;

/**
 * The Library's "unseen" mark and last-activity time, kept in Betta's own
 * storage and never in OCMS (spec 15). Meta's SystemUX writes these to OCMS
 * and to its own {@code library_v2_state} file on every tile tap, which fails
 * with no account and crashed SystemUX until QuestEnhancer guarded it; Betta
 * writes only here, so a tap can never fail for want of an account.
 *
 * <p>An app counts as unseen (new) only once the store has a baseline: on the
 * first load every installed app is marked seen, so the dot appears only for
 * apps installed afterwards, the way Meta's "new" mark reads. Keys left behind
 * by an uninstall are harmless and cost a few bytes.
 */
final class LibrarySeen {
    private static final String FILE = "library_seen";
    private static final String KEY_BASELINE = "_baseline";
    private static final String SUFFIX_SEEN = "_seen";

    private final SharedPreferences prefs;

    LibrarySeen(Context context) {
        prefs = Storage.prefs(context, FILE);
    }

    /** True once the first load has marked the apps present then as seen. */
    boolean hasBaseline() {
        return prefs.getBoolean(KEY_BASELINE, false);
    }

    /** Marks every given package seen and records the baseline (first load). */
    void setBaseline(Collection<String> packages) {
        SharedPreferences.Editor editor = prefs.edit();
        long now = System.currentTimeMillis();
        for (String pkg : packages) editor.putLong(key(pkg), now);
        editor.putBoolean(KEY_BASELINE, true);
        editor.apply();
    }

    /** New since the baseline and not yet opened from Betta. */
    boolean unseen(String pkg) {
        return hasBaseline() && !prefs.contains(key(pkg));
    }

    /** The app was opened from Betta: clear its unseen mark, note the time. */
    void markSeen(String pkg) {
        prefs.edit().putLong(key(pkg), System.currentTimeMillis()).apply();
    }

    /** Last time the app was opened from Betta, or 0. */
    long lastActivity(String pkg) {
        return prefs.getLong(key(pkg), 0L);
    }

    private static String key(String pkg) {
        return pkg + SUFFIX_SEEN;
    }
}
