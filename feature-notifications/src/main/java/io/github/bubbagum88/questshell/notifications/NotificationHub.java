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
import java.util.HashMap;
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

    private static BettaNotificationListener listener;
    private static final Map<String, StatusBarNotification> raw = new LinkedHashMap<>();
    private static final Map<String, Note> notes = new LinkedHashMap<>();
    private static final Set<String> toasted = new HashSet<>();
    private static final ToastQueue toasts = new ToastQueue();
    private static final List<Runnable> watchers = new ArrayList<>();
    private static final SeenStates seen = new SeenStates();
    private static final Handler main = new Handler(Looper.getMainLooper());
    /** Each shown toast's removal timer and when it was shown (ToastRules.remainingMs). */
    private static final Map<String, Runnable> toastTimers = new HashMap<>();
    private static final Map<String, Long> toastShownAt = new HashMap<>();

    private NotificationHub() {}

    /** The listener's component, for granting access. */
    public static ComponentName component(Context context) {
        return new ComponentName(context, BettaNotificationListener.class);
    }

    /** True while Android has Betta's listener bound. */
    public static boolean connected() { return listener != null; }

    public static List<Note> notes() { return new ArrayList<>(notes.values()); }

    /** The primary toast, or null. */
    public static Note toast() { return toasts.primary(); }

    /** The overflow toast (shown under the primary), or null. */
    public static Note overflowToast() { return toasts.overflow(); }

    /** The pointer is on a toast: hold its timer (stock pauses removal on hover). */
    public static void hoverEnter(Note note) {
        Runnable timer = toastTimers.get(note.key);
        if (timer != null) main.removeCallbacks(timer);
    }

    /** The pointer left: the timer runs again from when it was shown (stock). */
    public static void hoverExit(Note note) {
        Runnable timer = toastTimers.get(note.key);
        Long shownAt = toastShownAt.get(note.key);
        if (timer == null || shownAt == null) return;
        main.removeCallbacks(timer);
        main.postDelayed(timer, Math.max(0, ToastRules.remainingMs(note, shownAt, System.currentTimeMillis())));
    }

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
        stopAllTimers();
        Log.i(TAG, "listener disconnected");
        changed();
    }

    static void posted(BettaNotificationListener service, StatusBarNotification sbn,
                       NotificationListenerService.RankingMap ranking) {
        Note note = toNote(service, sbn, ranking);
        raw.put(sbn.getKey(), sbn);
        notes.put(sbn.getKey(), note);
        // An update to a notification already toasted (progress, a new
        // message): refresh its toast where it is shown or waiting. offer()
        // finds the existing key first; it never adds a new toast here.
        if (toasted.contains(note.key) && toasts.contains(note.key)) applied(service, toasts.offer(note), sbn);
        NotificationPrefs prefs = new NotificationPrefs(service);
        String blocked = NotificationRules.toastBlocked(note, doNotDisturb(service), prefs.toasts(),
                prefs.muted(note.packageName), toasted.contains(note.key));
        if (blocked == null) {
            toasted.add(note.key);
            applied(service, toasts.offer(note), sbn);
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
        stopTimer(key);
        if (toasts.remove(key)) drainToasts();
        changed();
    }

    static void changed() {
        for (Runnable watcher : new ArrayList<>(watchers)) watcher.run();
    }

    /** Opens what the notification points to; clears it when it asks to be. */
    public static boolean open(Note note) {
        StatusBarNotification sbn = raw.get(note.key);
        if (sbn == null) return false;
        Notification n = sbn.getNotification();
        PendingIntent target;
        switch (ToastRules.clickTarget(n.contentIntent != null, firstActionIntent(n) != null)) {
            case CONTENT: target = n.contentIntent; break;
            case FIRST_ACTION: target = firstActionIntent(n); break;
            default:
                Log.w(TAG, "notification from " + note.packageName + " has nothing to click");
                return false;
        }
        try {
            // The app's own PendingIntent: the system starts it on the main display, so a
            // notification that opens an activity leaves Home (docs/ESCAPE-PATHS.md).
            Log.w(TAG, "escape to the flat screen: notification from " + note.packageName
                    + " opens through its own PendingIntent");
            target.send();
        } catch (PendingIntent.CanceledException e) {
            return false;
        }
        if ((sbn.getNotification().flags & Notification.FLAG_AUTO_CANCEL) != 0) dismiss(note);
        return true;
    }

    private static PendingIntent firstActionIntent(Notification n) {
        if (n.actions == null || n.actions.length == 0 || n.actions[0] == null) return null;
        return n.actions[0].actionIntent;
    }

    /**
     * The shell took or gave back focus while an app is in front (stock: the menu button
     * over an app). Taking focus starts every shown toast's time again from now; giving it
     * back lets each run out from then.
     *
     * @return true when the caller should open the notifications panel for the primary
     *     toast (it stays in the feed and has something to click)
     */
    public static boolean shellFocusChanged(boolean focused) {
        long now = System.currentTimeMillis();
        for (Map.Entry<String, Runnable> e : toastTimers.entrySet()) {
            main.removeCallbacks(e.getValue());
            if (focused) toastShownAt.put(e.getKey(), now);
            Note note = notes.get(e.getKey());
            Long shownAt = toastShownAt.get(e.getKey());
            long left = note == null || shownAt == null ? 0
                    : ToastRules.remainingMs(note, shownAt, now);
            main.postDelayed(e.getValue(), Math.max(0, left));
        }
        Note primary = toasts.primary();
        if (!focused || primary == null) return false;
        StatusBarNotification sbn = raw.get(primary.key);
        if (sbn == null) return false;
        Notification n = sbn.getNotification();
        Boolean persistExtra = n.extras != null && n.extras.containsKey(ToastRules.EXTRA_PERSIST)
                ? n.extras.getBoolean(ToastRules.EXTRA_PERSIST) : null;
        // No VR extras on Lineage, and Android keeps every notification in the shade until it
        // is cancelled, so "persist by default" is on.
        boolean stays = ToastRules.staysInFeed(persistExtra, null, true);
        boolean clickable = ToastRules.clickTarget(n.contentIntent != null,
                firstActionIntent(n) != null) != ToastRules.ClickTarget.NONE;
        return ToastRules.focusOpensFeed(stays, clickable);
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

    /** A toast's time is up: free its slot and let the next one in. */
    private static void toastTimeUp(String key) {
        stopTimer(key);
        if (toasts.remove(key)) drainToasts();
        changed();
    }

    private static void drainToasts() {
        ToastQueue.Result next = toasts.drain();
        if (next != null && listener != null) applied(listener, next, raw.get(next.shown.key));
    }

    /** Starts timers and sound for what the queue just did. */
    private static void applied(Context context, ToastQueue.Result result, StatusBarNotification sbn) {
        if (result.queued()) return;
        if (result.closed != null) stopTimer(result.closed.key);
        startTimer(result.shown);
        if (!result.updated && sbn != null && new NotificationPrefs(context).sound()) {
            playSound(context, sbn.getNotification());
        }
    }

    private static void startTimer(Note note) {
        stopTimer(note.key);
        final String key = note.key;
        Runnable timer = () -> toastTimeUp(key);
        toastTimers.put(key, timer);
        toastShownAt.put(key, System.currentTimeMillis());
        main.postDelayed(timer, ToastRules.durationMs(note));
    }

    private static void stopTimer(String key) {
        Runnable timer = toastTimers.remove(key);
        if (timer != null) main.removeCallbacks(timer);
        toastShownAt.remove(key);
    }

    private static void stopAllTimers() {
        for (Runnable timer : toastTimers.values()) main.removeCallbacks(timer);
        toastTimers.clear();
        toastShownAt.clear();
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
                sbn.getGroupKey(), n.getGroup() != null, (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0, progress,
                extras == null ? null : extras.getString(ToastRules.EXTRA_DURATION));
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
