package io.github.bubbagum88.questshell.notifications;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/**
 * The notifications feed's rules, rewritten from stock SystemUX 455910822's
 * notifications panel app (its source handler, group manager, auto-group
 * helper and time-ago helper; read 2026-12-16, behaviour only). Pure Java.
 */
public final class FeedRules {
    private FeedRules() {}

    /** Stock keeps at most 48 feed items and removes the oldest past that. */
    public static final int MAX_FEED = 48;
    /** Stock auto-groups an app's ungrouped notifications of one day once there are 2. */
    public static final int AUTO_GROUP_AT = 2;

    /** One feed row: the parent shown, and the children under it (newest first). */
    public static final class Entry {
        public final Note parent;
        public final List<Note> children;

        Entry(Note parent, List<Note> children) {
            this.parent = parent;
            this.children = children;
        }

        public boolean isGroup() { return !children.isEmpty(); }
    }

    private static final Comparator<Note> NEWEST_FIRST = (a, b) -> Long.compare(b.postTime, a.postTime);

    /** The listed notes that stay: newest first, trimmed to {@link #MAX_FEED}. */
    public static List<Note> kept(List<Note> notes) {
        List<Note> out = new ArrayList<>();
        for (Note n : notes) if (NotificationRules.listed(n)) out.add(n);
        out.sort(NEWEST_FIRST);
        return out.size() > MAX_FEED ? new ArrayList<>(out.subList(0, MAX_FEED)) : out;
    }

    /** The ones past {@link #MAX_FEED} that stock removes (oldest). */
    public static List<Note> overflow(List<Note> notes) {
        List<Note> out = new ArrayList<>();
        for (Note n : notes) if (NotificationRules.listed(n)) out.add(n);
        out.sort(NEWEST_FIRST);
        return out.size() > MAX_FEED ? new ArrayList<>(out.subList(MAX_FEED, out.size())) : new ArrayList<>();
    }

    /**
     * Stock's auto-group key: package and the posting day in the device's time
     * zone ({@code pkg_yyyyMMdd}).
     */
    static String autoGroupKey(Note n, TimeZone zone) {
        SimpleDateFormat day = new SimpleDateFormat("yyyyMMdd", Locale.ROOT);
        day.setTimeZone(zone);
        return n.packageName + "_" + day.format(new Date(n.postTime));
    }

    /**
     * The feed: notes in an app's group stay together; ungrouped ones of one
     * app and day are grouped once there are {@link #AUTO_GROUP_AT}; progress
     * notifications are never auto-grouped. In each group the parent is the
     * summary if there is one, else the newest; groups are ordered by their
     * parent's time, newest first.
     */
    public static List<Entry> feed(List<Note> notes, String onlyPackage, TimeZone zone) {
        List<Note> kept = new ArrayList<>();
        for (Note n : kept(notes)) if (onlyPackage == null || onlyPackage.equals(n.packageName)) kept.add(n);

        Map<String, Integer> autoCounts = new HashMap<>();
        for (Note n : kept) {
            if (autoGroupable(n)) autoCounts.merge(autoGroupKey(n, zone), 1, Integer::sum);
        }
        Map<String, List<Note>> groups = new LinkedHashMap<>();
        for (Note n : kept) {
            String key;
            if (n.inAppGroup) key = "g:" + n.groupKey;
            else if (autoGroupable(n) && autoCounts.get(autoGroupKey(n, zone)) >= AUTO_GROUP_AT) key = "a:" + autoGroupKey(n, zone);
            else key = "k:" + n.key;
            groups.computeIfAbsent(key, k -> new ArrayList<>()).add(n);
        }
        List<Entry> out = new ArrayList<>();
        for (List<Note> members : groups.values()) {
            members.sort(NEWEST_FIRST);
            Note parent = members.get(0);
            for (Note m : members) if (m.groupSummary) { parent = m; break; }
            List<Note> children = new ArrayList<>(members);
            children.remove(parent);
            out.add(new Entry(parent, children));
        }
        out.sort((a, b) -> NEWEST_FIRST.compare(a.parent, b.parent));
        return out;
    }

    private static boolean autoGroupable(Note n) {
        return !n.inAppGroup && n.progress < 0;
    }

    /**
     * Stock's short "time ago": under a minute "now", then minutes "5m", hours
     * "3h", "Yesterday" for one to two days, days "4d" under a week, weeks "2w"
     * under 30 days, months under a year, then "MMM d, yyyy".
     * Our change: stock writes months as "%sm", the same as minutes, and adds a
     * space after weeks; Betta writes "3mo" and "2w".
     */
    public static String timeAgo(long nowMs, long postedMs, TimeZone zone) {
        long s = (nowMs - postedMs) / 1000;
        long min = 60, hour = 60 * min, day = 24 * hour, week = 7 * day, month = 30 * day, year = 365 * day;
        if (s < min) return "now";
        if (s < hour) return (s / min) + "m";
        if (s < day) return (s / hour) + "h";
        if (s < 2 * day) return "Yesterday";
        if (s < week) return (s / day) + "d";
        if (s < month) return (s / week) + "w";
        if (s < year) return (s / month) + "mo";
        SimpleDateFormat f = new SimpleDateFormat("MMM d',' yyyy", Locale.US);
        f.setTimeZone(zone);
        return f.format(new Date(postedMs));
    }
}
