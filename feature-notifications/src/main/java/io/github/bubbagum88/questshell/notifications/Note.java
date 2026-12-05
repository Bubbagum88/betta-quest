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

    public Note(String key, String packageName, String appLabel, String title, String text,
                String category, String channelId, int importance, long postTime, boolean clearable) {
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
    }
}
