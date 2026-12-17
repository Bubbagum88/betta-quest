package io.github.bubbagum88.questshell.notifications;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import io.github.bubbagum88.questshell.core.NotificationPrefs;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The notifications Betta's listener sees, and the toast queue. Main thread
 * only (the listener's callbacks and the views both run there). Features
 * {@link #watch} it for changes.
 */
public final class NotificationHub {
    private static final String TAG = "Betta/Notif";
    /** How long a toast stays (stock: the notification's named length; not traced). */
    static final long TOAST_MS = 5000;

    private static BettaNotificationListener listener;
    private static final Map<String, StatusBarNotification> raw = new LinkedHashMap<>();
    private static final Map<String, Note> notes = new LinkedHashMap<>();
    private static final Set<String> toasted = new HashSet<>();
    private static final ToastQueue toasts = new ToastQueue();
    private static final List<Runnable> watchers = new ArrayList<>();
    private static final SeenStates seen = new SeenStates();
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final Runnable toastTimeUp = NotificationHub::nextToast;

    private NotificationHub() {}

    /** The listener's component, for granting access. */
    public static ComponentName component(Context context) {
        return new ComponentName(context, BettaNotificationListener.class);
    }

    /** True while Android has Betta's listener bound. */
    public static boolean connected() { return listener != null; }

    public static List<Note> notes() { return new ArrayList<>(notes.values()); }

    public static Note toast() { return toasts.current(); }

    /** How far the user got with each notification (stock seen states). */
    public static SeenStates seen() { return seen; }

    /** The bar badge: listed notifications not yet seen. */
    public static int unseenCount() { return seen.unseen(notes()); }

    public static void watch(Runnable watcher) {
        if (!watchers.contains(watcher)) watchers.add(watcher);
    }

    public static void unwatch(Runnable watcher) {
        watchers.remove(watcher);
    }

    static void connected(BettaNotificationListener service) {
        listener = service;
        raw.clear();
        notes.clear();
        StatusBarNotification[] active;
        try {
            active = service.getActiveNotifications();
        } catch (SecurityException e) {
            active = null;
        }
        NotificationListenerService.RankingMap ranking = service.getCurrentRanking();
        if (active != null) {
            for (StatusBarNotification sbn : active) {
                Note note = toNote(service, sbn, ranking);
                raw.put(sbn.getKey(), sbn);
                notes.put(sbn.getKey(), note);
                toasted.add(sbn.getKey());   // already there: no toast for old ones
            }
        }
        Log.i(TAG, "listener connected, " + notes.size() + " notifications");
        changed();
    }

    static void disconnected(BettaNotificationListener service) {
        if (listener != service) return;
        listener = null;
        raw.clear();
        notes.clear();
        toasts.clear();
        main.removeCallbacks(toastTimeUp);
        Log.i(TAG, "listener disconnected");
        changed();
    }

    static void posted(BettaNotificationListener service, StatusBarNotification sbn,
                       NotificationListenerService.RankingMap ranking) {
        Note note = toNote(service, sbn, ranking);
        raw.put(sbn.getKey(), sbn);
        notes.put(sbn.getKey(), note);
        // An update to a notification already toasted (progress, a new
        // message): refresh its toast if it is shown or queued. offer() only
        // replaces an existing key; it never adds a new toast here.
        if (toasted.contains(note.key) && toasts.contains(note.key)) toasts.offer(note);
        NotificationPrefs prefs = new NotificationPrefs(service);
        String blocked = NotificationRules.toastBlocked(note, doNotDisturb(service), prefs.toasts(),
                prefs.muted(note.packageName), toasted.contains(note.key));
        if (blocked == null) {
            toasted.add(note.key);
            if (toasts.offer(note)) startToast(service, sbn);
        } else if (NotificationRules.wantsToast(note)) {
            Log.i(TAG, "no toast for " + note.packageName + ": " + blocked);
        }
        changed();
    }

    static void removed(String key) {
        seen.remove(key);
        raw.remove(key);
        notes.remove(key);
        toasted.remove(key);
        if (toasts.remove(key)) nextToast();
        changed();
    }

    static void changed() {
        for (Runnable watcher : new ArrayList<>(watchers)) watcher.run();
    }

    /** Opens what the notification points to; clears it when it asks to be. */
    public static boolean open(Note note) {
        StatusBarNotification sbn = raw.get(note.key);
        if (sbn == null || sbn.getNotification().contentIntent == null) return false;
        try {
            // The app's own PendingIntent: the system starts it on the main display, so a
            // notification that opens an activity leaves Home (docs/ESCAPE-PATHS.md).
            Log.w(TAG, "escape to the flat screen: notification from " + note.packageName
                    + " opens through its own PendingIntent");
            sbn.getNotification().contentIntent.send();
        } catch (PendingIntent.CanceledException e) {
            return false;
        }
        if ((sbn.getNotification().flags & Notification.FLAG_AUTO_CANCEL) != 0) dismiss(note);
        return true;
    }

    public static void dismiss(Note note) {
        if (listener != null) listener.cancelNotification(note.key);
    }

    public static void dismissAll() {
        if (listener != null) listener.cancelAllNotifications();
    }

    /** The notification's own buttons that need no typed reply. */
    public static List<Notification.Action> actions(Note note) {
        List<Notification.Action> out = new ArrayList<>();
        StatusBarNotification sbn = raw.get(note.key);
        if (sbn == null || sbn.getNotification().actions == null) return out;
        for (Notification.Action action : sbn.getNotification().actions) {
            if (action.actionIntent == null || action.title == null) continue;
            if (action.getRemoteInputs() != null && action.getRemoteInputs().length > 0) continue;
            out.add(action);
        }
        return out;
    }

    public static void runAction(Notification.Action action) {
        try {
            action.actionIntent.send();
        } catch (PendingIntent.CanceledException e) {
            Log.w(TAG, "action gone: " + action.title);
        }
    }

    private static void nextToast() {
        main.removeCallbacks(toastTimeUp);
        Note next = toasts.advance();
        if (next != null && listener != null) startToast(listener, raw.get(next.key));
        changed();
    }

    private static void startToast(Context context, StatusBarNotification sbn) {
        main.removeCallbacks(toastTimeUp);
        main.postDelayed(toastTimeUp, TOAST_MS);
        if (sbn != null && new NotificationPrefs(context).sound()) playSound(context, sbn.getNotification());
    }

    /** The notification's own sound, else the default notification sound. */
    private static void playSound(Context context, Notification notification) {
        Uri sound = notification.sound != null ? notification.sound
                : RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
        if (sound == null) return;
        try {
            Ringtone ringtone = RingtoneManager.getRingtone(context, sound);
            if (ringtone != null) ringtone.play();
        } catch (RuntimeException e) {
            Log.w(TAG, "can't play toast sound", e);
        }
    }

    /** Android's do not disturb (any filter but "all"). */
    private static boolean doNotDisturb(NotificationListenerService service) {
        int filter = service.getCurrentInterruptionFilter();
        return filter != NotificationListenerService.INTERRUPTION_FILTER_ALL
                && filter != NotificationListenerService.INTERRUPTION_FILTER_UNKNOWN;
    }

    private static Note toNote(Context context, StatusBarNotification sbn,
                               NotificationListenerService.RankingMap rankingMap) {
        Notification n = sbn.getNotification();
        Bundle extras = n.extras;
        CharSequence title = extras == null ? null : extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence text = extras == null ? null : extras.getCharSequence(Notification.EXTRA_TEXT);
        if (text == null && extras != null) text = extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
        int importance = NotificationManager.IMPORTANCE_UNSPECIFIED;
        NotificationListenerService.Ranking ranking = new NotificationListenerService.Ranking();
        if (rankingMap != null && rankingMap.getRanking(sbn.getKey(), ranking)) importance = ranking.getImportance();
        if (importance == NotificationManager.IMPORTANCE_UNSPECIFIED) {
            // No ranking: fall back to the old priority field.
            importance = n.priority > Notification.PRIORITY_DEFAULT
                    ? NotificationRules.IMPORTANCE_HIGH : NotificationRules.IMPORTANCE_DEFAULT;
        }
        float progress = -1f;
        if (extras != null) {
            int max = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0);
            boolean indeterminate = extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false);
            if (max > 0 && !indeterminate) progress = Math.max(0f, Math.min(1f, extras.getInt(Notification.EXTRA_PROGRESS, 0) / (float) max));
        }
        return new Note(sbn.getKey(), sbn.getPackageName(), label(context, sbn.getPackageName()),
                title == null ? null : title.toString(), text == null ? null : text.toString(),
                n.category, n.getChannelId(), importance, sbn.getPostTime(), sbn.isClearable(),
                sbn.getGroupKey(), n.getGroup() != null, (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0, progress);
    }

    private static String label(Context context, String pkg) {
        PackageManager pm = context.getPackageManager();
        try {
            ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
            return pm.getApplicationLabel(info).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }
}
