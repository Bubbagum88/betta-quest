package io.github.bubbagum88.questshell.notifications;

/**
 * Which toast lane a notification takes and how long it stays. Read from
 * SystemUX v50's toast controller and the notification attribute checks
 * (see docs/PORT-OVERLAY-NOTIFICATIONS-QS.md); the lanes and lengths are
 * stock's, the way a notification is sorted into a lane is Betta's, because
 * stock keys them on Meta's own packages and ids, which Lineage does not have.
 */
public final class ToastRules {
    /** The extra an app sets to name its toast length (interop key, as stock reads it). */
    public static final String EXTRA_DURATION = "aui_notif_duration";

    /**
     * Toast lanes, best first by {@link #rank}. Stock numbers: calling -1,
     * progress 0, safety 1, critical 2, normal 3.
     */
    public enum Lane {
        CALLING(-1), PROGRESS(0), SAFETY(1), CRITICAL(2), NORMAL(3);

        public final int rank;

        Lane(int rank) { this.rank = rank; }
    }

    /** Named toast lengths in seconds (stock's list). */
    public enum Length {
        DEFAULT(5), SHORT(3), LONG(7), EXTENDED(15), CALLING(30), INDEFINITE(100000);

        public final int seconds;

        Length(int seconds) { this.seconds = seconds; }
    }

    private ToastRules() {}

    /**
     * Betta's sorting: a call is CALLING; Android's error and alarm
     * categories are SAFETY (Betta's own system alerts post as errors);
     * maximum importance or the system category is CRITICAL; a running
     * progress bar is PROGRESS; everything else NORMAL. Stock checks in the
     * same order: calling, safety, critical, progress.
     */
    public static Lane lane(Note n) {
        if ("call".equals(n.category)) return Lane.CALLING;
        if ("err".equals(n.category) || "alarm".equals(n.category)) return Lane.SAFETY;
        if (n.importance >= 5 || "sys".equals(n.category)) return Lane.CRITICAL;
        if (n.progress >= 0) return Lane.PROGRESS;
        return Lane.NORMAL;
    }

    /**
     * How long the toast stays, in ms. The app's named length wins (any case);
     * an unknown name is DEFAULT. INDEFINITE is only honoured by stock under
     * its test automation, so Betta treats it as DEFAULT. A call with no name
     * gets CALLING (Betta: stock's calls name it themselves). Stock returned
     * 5 instead of 5000 for a notification with no extras at all; Betta
     * returns DEFAULT in ms.
     */
    public static long durationMs(Note n) {
        Length length = Length.DEFAULT;
        boolean named = false;
        if (n.durationName != null) {
            for (Length l : Length.values()) {
                if (l.name().equalsIgnoreCase(n.durationName)) {
                    length = l;
                    named = true;
                    break;
                }
            }
        }
        if (length == Length.INDEFINITE) length = Length.DEFAULT;
        if (!named && lane(n) == Lane.CALLING) length = Length.CALLING;
        return length.seconds * 1000L;
    }

    /**
     * Time left after a hover ends. Stock counts from when the toast was
     * shown, so time spent hovering is not given back; zero or less means
     * it closes at once.
     */
    public static long remainingMs(Note n, long shownAt, long now) {
        return durationMs(n) - (now - shownAt);
    }

    /** What a click on a toast fires (stock: the content intent, else the first action's). */
    public enum ClickTarget { CONTENT, FIRST_ACTION, NONE }

    public static ClickTarget clickTarget(boolean hasContentIntent, boolean firstActionHasIntent) {
        if (hasContentIntent) return ClickTarget.CONTENT;
        if (firstActionHasIntent) return ClickTarget.FIRST_ACTION;
        return ClickTarget.NONE;
    }

    /** Extra a sender sets to say its notification stays in the feed (stock name). */
    public static final String EXTRA_PERSIST = "vrshell_aui_persist";

    /**
     * Whether the notification stays in the feed after its toast (stock order): the
     * {@link #EXTRA_PERSIST} extra when the sender set it, else the VR extras' feed request
     * when the sender sent VR extras, else the "persist by default" setting.
     *
     * @param persistExtra the extra's value, or null when it is not set
     * @param vrFeedRequest the VR extras' feed request, or null when there are no VR extras
     */
    public static boolean staysInFeed(Boolean persistExtra, Boolean vrFeedRequest,
            boolean persistByDefault) {
        if (persistExtra != null) return persistExtra;
        if (vrFeedRequest != null) return vrFeedRequest;
        return persistByDefault;
    }

    /**
     * The shell took focus over an app while a toast shows (the user pressed the menu
     * button): stock opens the notifications panel for the primary toast when it stays in
     * the feed and has something to click. Stock's Messenger, chats and people routes are
     * account features and are dropped.
     */
    public static boolean focusOpensFeed(boolean staysInFeed, boolean hasClickAction) {
        return staysInFeed && hasClickAction;
    }

    /** Action extra naming a countdown length; the action runs itself when it ends (stock name). */
    public static final String EXTRA_COUNT_DOWN = "count_down_duration";

    /**
     * An action button's countdown in ms, from a {@link Length} name (any case). Unknown
     * names and INDEFINITE are DEFAULT, as stock reads them. Null name: no countdown, -1.
     */
    public static long countdownMs(String name) {
        if (name == null) return -1;
        for (Length l : Length.values()) {
            if (l.name().equalsIgnoreCase(name)) {
                return (l == Length.INDEFINITE ? Length.DEFAULT : l).seconds * 1000L;
            }
        }
        return Length.DEFAULT.seconds * 1000L;
    }

    /** Countdown fill, 0 to 100, from the time left (stock: elapsed * 100 / total). */
    public static int countdownPercent(long totalMs, long leftMs) {
        if (totalMs <= 0) return 100;
        long elapsed = Math.max(0, Math.min(totalMs, totalMs - leftMs));
        return (int) (elapsed * 100 / totalMs);
    }
}
