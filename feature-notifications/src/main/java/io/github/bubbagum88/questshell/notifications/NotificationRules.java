package io.github.bubbagum88.questshell.notifications;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Which notifications are listed and which toast (spec 13). Stock's inputs,
 * Betta's plain terms: listed when it has a title or text and is not
 * Android's "drawing over other apps" notice; toasts when it is listed, asks
 * for more than default importance (stock's default) and is not a
 * recommendation, unless do not disturb is on, toasts are off, the user muted
 * the app, or it already toasted.
 */
public final class NotificationRules {
    /** NotificationManager.IMPORTANCE_DEFAULT and IMPORTANCE_HIGH. */
    public static final int IMPORTANCE_DEFAULT = 3, IMPORTANCE_HIGH = 4;
    /** Android's channel for "app is displaying over other apps" notices. */
    static final String ALERT_WINDOW_CHANNEL = "com.android.server.wm.AlertWindowNotification";

    private NotificationRules() {}

    public static boolean listed(Note n) {
        boolean content = !n.title.trim().isEmpty() || !n.text.trim().isEmpty();
        boolean alertWindow = n.channelId != null && n.channelId.startsWith(ALERT_WINDOW_CHANNEL);
        return content && !alertWindow;
    }

    /** The notification asks for a toast (before the user's switches). */
    public static boolean wantsToast(Note n) {
        return listed(n) && n.importance > IMPORTANCE_DEFAULT && !"recommendation".equals(n.category);
    }

    /** Null when it toasts, else why not (for the log). */
    public static String toastBlocked(Note n, boolean doNotDisturb, boolean toastsOn,
                                      boolean appMuted, boolean alreadyToasted) {
        if (!wantsToast(n)) return "not asking for a toast";
        if (alreadyToasted) return "already toasted";
        if (!toastsOn) return "toasts off";
        if (doNotDisturb) return "do not disturb";
        if (appMuted) return "app muted";
        return null;
    }

    /** Queue order: calls and alarms first, then by importance (spec 13, our changes). */
    public static int rank(Note n) {
        if ("call".equals(n.category) || "alarm".equals(n.category)) return 0;
        return n.importance >= IMPORTANCE_HIGH ? 1 : 2;
    }

    /** One app's notifications, newest first. */
    public static final class Group {
        public final String packageName;
        public final String appLabel;
        public final List<Note> notes = new ArrayList<>();

        Group(String packageName, String appLabel) {
            this.packageName = packageName;
            this.appLabel = appLabel;
        }
    }

    /**
     * The listed notifications grouped by app, newest first, and the apps
     * ordered by their newest notification. {@code onlyPackage} filters to
     * one app (null for all).
     */
    public static List<Group> grouped(List<Note> notes, String onlyPackage) {
        List<Note> sorted = new ArrayList<>();
        for (Note n : notes) {
            if (!listed(n)) continue;
            if (onlyPackage != null && !onlyPackage.equals(n.packageName)) continue;
            sorted.add(n);
        }
        sorted.sort(Comparator.comparingLong((Note n) -> n.postTime).reversed());
        Map<String, Group> groups = new LinkedHashMap<>();
        for (Note n : sorted) {
            Group g = groups.get(n.packageName);
            if (g == null) {
                g = new Group(n.packageName, n.appLabel);
                groups.put(n.packageName, g);
            }
            g.notes.add(n);
        }
        return new ArrayList<>(groups.values());
    }

    /** How many listed notifications there are. */
    public static int count(List<Note> notes) {
        int count = 0;
        for (Note n : notes) if (listed(n)) count++;
        return count;
    }
}
