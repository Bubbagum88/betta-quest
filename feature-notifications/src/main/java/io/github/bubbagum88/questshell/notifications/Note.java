package io.github.bubbagum88.questshell.notifications;

/** One notification as Betta shows it: plain values only, so the rules are testable. */
public final class Note {
    public final String key;
    public final String packageName;
    public final String appLabel;
    public final String title;
    public final String text;
    public final String category;
    public final String channelId;
    /** Android's importance scale (NotificationManager.IMPORTANCE_*). */
    public final int importance;
    public final long postTime;
    public final boolean clearable;
    /** Android's group key (StatusBarNotification.getGroupKey()); a lone notification's is unique. */
    public final String groupKey;
    /** The app put it in a group of its own (Notification.getGroup() set). */
    public final boolean inAppGroup;
    /** It is its group's summary (FLAG_GROUP_SUMMARY). */
    public final boolean groupSummary;
    /** Progress 0..1 while a progress bar runs; negative when there is none. */
    public final float progress;
    /** The toast length the app named (extra key {@link ToastRules#EXTRA_DURATION}); null when none. */
    public final String durationName;

    public Note(String key, String packageName, String appLabel, String title, String text,
                String category, String channelId, int importance, long postTime, boolean clearable) {
        this(key, packageName, appLabel, title, text, category, channelId, importance, postTime, clearable,
                key, false, false, -1f);
    }

    public Note(String key, String packageName, String appLabel, String title, String text,
                String category, String channelId, int importance, long postTime, boolean clearable,
                String groupKey, boolean inAppGroup, boolean groupSummary, float progress) {
        this(key, packageName, appLabel, title, text, category, channelId, importance, postTime, clearable,
                groupKey, inAppGroup, groupSummary, progress, null);
    }

    public Note(String key, String packageName, String appLabel, String title, String text,
                String category, String channelId, int importance, long postTime, boolean clearable,
                String groupKey, boolean inAppGroup, boolean groupSummary, float progress,
                String durationName) {
        this.key = key;
        this.packageName = packageName;
        this.appLabel = appLabel == null ? packageName : appLabel;
        this.title = title == null ? "" : title;
        this.text = text == null ? "" : text;
        this.category = category;
        this.channelId = channelId;
        this.importance = importance;
        this.postTime = postTime;
        this.clearable = clearable;
        this.groupKey = groupKey == null ? key : groupKey;
        this.inAppGroup = inAppGroup;
        this.groupSummary = groupSummary;
        this.progress = progress;
        this.durationName = durationName;
    }
}
