package io.github.bubbagum88.questshell.core;

import java.util.ArrayList;
import java.util.List;

/** List rules for recent apps (spec 02), kept apart from storage so they can be tested on a PC. */
final class RecentOrder {
    static final int KEEP = 10;

    private RecentOrder() {}

    /** Moves the package to the front (adding it if new) and keeps at most {@link #KEEP}. */
    static List<String> touch(List<String> recents, String pkg) {
        List<String> out = new ArrayList<>(recents);
        out.remove(pkg);
        out.add(0, pkg);
        while (out.size() > KEEP) out.remove(out.size() - 1);
        return out;
    }

    /**
     * The stock bar's rule for an app that came to the front (SystemUX 455910822,
     * its recent-apps list): a pinned app never enters the list, and an app
     * already among the first {@code slots} entries stays where it is, so the
     * recents on the bar do not shuffle each time one is opened. Anything else
     * moves to the front. The list is kept to {@link #KEEP}.
     */
    static List<String> touch(List<String> recents, String pkg, List<String> pins, int slots) {
        if (pkg == null || pkg.isEmpty() || pins.contains(pkg)) return recents;
        if (recents.subList(0, Math.min(recents.size(), Math.max(0, slots))).contains(pkg)) return recents;
        return touch(recents, pkg);
    }

    /** Touches each package in order, oldest first, so the newest ends up in front (stock's rule). */
    static List<String> touchAll(List<String> recents, List<String> oldestFirst, List<String> pins, int slots) {
        List<String> out = recents;
        for (String pkg : oldestFirst) out = touch(out, pkg, pins, slots);
        return out;
    }

    /** Touches each package in order, oldest first, so the newest ends up in front. */
    static List<String> touchAll(List<String> recents, List<String> oldestFirst) {
        List<String> out = recents;
        for (String pkg : oldestFirst) out = touch(out, pkg);
        return out;
    }

    static List<String> remove(List<String> recents, String pkg) {
        List<String> out = new ArrayList<>(recents);
        out.remove(pkg);
        return out;
    }

    /**
     * What the dock shows: recent packages that are installed and not pinned,
     * newest first, at most {@code slots}.
     */
    static List<String> visible(List<String> recents, List<String> pins, java.util.Set<String> installed, int slots) {
        List<String> out = new ArrayList<>();
        for (String pkg : recents) {
            if (out.size() >= slots) break;
            if (installed.contains(pkg) && !pins.contains(pkg)) out.add(pkg);
        }
        return out;
    }
}
