package io.github.bubbagum88.questshell.settings;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Rules of the App locks page, from the stock Settings app lock section (port map
 * settings-classes.md, app lock rows; v50): a filter of All, Locked or Unlocked (kept between
 * visits; changing it clears the selection), apps most recently used first, and one button
 * that reads "Select all" until every shown app is selected, then "Deselect all". Stock's
 * age-rating filters are left out: Betta has no rating data. Pure, tested without a headset.
 */
final class AppLockList {
    enum Filter {
        ALL("All apps"), LOCKED("Locked"), UNLOCKED("Unlocked");

        final String label;

        Filter(String label) { this.label = label; }

        static Filter of(String name) {
            for (Filter f : values()) if (f.name().equals(name)) return f;
            return ALL;
        }
    }

    private AppLockList() {}

    /** The packages to show, in order: filtered, most recently used first, ties keep order. */
    static List<String> shown(List<String> packages, Collection<String> locked, Filter filter,
                              Map<String, Long> lastUsed) {
        List<String> out = new ArrayList<>();
        for (String pkg : packages) {
            boolean isLocked = locked.contains(pkg);
            if (filter == Filter.LOCKED && !isLocked) continue;
            if (filter == Filter.UNLOCKED && isLocked) continue;
            out.add(pkg);
        }
        out.sort((a, b) -> Long.compare(used(lastUsed, b), used(lastUsed, a)));
        return out;
    }

    private static long used(Map<String, Long> lastUsed, String pkg) {
        Long t = lastUsed.get(pkg);
        return t == null ? 0 : t;
    }

    /** Stock's rule: every shown app is selected (and there is at least one). */
    static boolean allSelected(List<String> shown, Set<String> selected) {
        return !shown.isEmpty() && selected.containsAll(shown);
    }

    static String selectButton(List<String> shown, Set<String> selected) {
        return allSelected(shown, selected) ? "Deselect all" : "Select all";
    }
}
