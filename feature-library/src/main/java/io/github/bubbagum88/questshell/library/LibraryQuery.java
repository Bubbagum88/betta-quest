package io.github.bubbagum88.questshell.library;

import io.github.bubbagum88.questshell.core.AppEntry;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Filter, search and sort rules of the Library, with no Android UI in them.
 *
 * <p>Rewritten from the stock Library (SystemUX 455910822, firmware
 * user-49845030443200410): its sorter, filter list, keyword search and sort
 * helpers (shell rewrite checklist, quest1-DECOMP research/shell/rewrite-checklist).
 * What the stock shell does and what Betta does differently is noted on each rule.
 */
final class LibraryQuery {
    /**
     * Stock offers three sorts, Recent first and the default. Its "least recent"
     * sort exists but is listed as unused and never offered, so Betta drops it.
     */
    enum Sort {
        RECENT("Recent"), A_TO_Z("A - Z"), Z_TO_A("Z - A");

        final String label;
        Sort(String label) { this.label = label; }

        static final Sort DEFAULT = RECENT;
    }

    /**
     * Stock's filter list in its order, minus the ones that need Meta's store or
     * account (Installed, Updates, Not installed, Demos, Shared, Prototypes and
     * Company managed tell installed and entitled apps apart, or read server
     * data; on a headset with no store every listed app is installed). Then
     * Betta's own: VR, 2D, Store apps, System and Hidden.
     *
     * <p>The enum names are what Library saves, so SIDELOADED keeps its name.
     */
    enum Filter {
        ALL("All"),
        META_APPS("Meta Quest apps"),
        TUTORIALS("Tutorials"),
        SIDELOADED("Unknown Sources"),
        VR("VR"), FLAT("2D"), STORE("Store apps"), SYSTEM("System"), HIDDEN("Hidden");

        final String label;
        Filter(String label) { this.label = label; }
    }

    /** Meta's own apps, the stock "Meta Quest apps" filter (its placeholder entries for apps that are not packages left out). */
    static final Set<String> META_APP_PACKAGES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "com.facebook.arvr.quillplayer", "com.oculus.cinema", "com.oculus.fitnesstracker",
            "com.oculus.gamingactivity", "com.oculus.venues", "com.oculus.browser", "com.oculus.tv",
            "com.oculus.mediagallery", "com.oculus.explore", "com.oculus.systemsearch", "com.oculus.store",
            "com.oculus.helpcenter", "com.oculus.assistant")));

    /** The stock Tutorials filter's packages (the first-run and hands tutorials). */
    static final Set<String> TUTORIAL_PACKAGES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "com.oculus.MontereySetup", "com.oculus.MiramarSetupRetail", "com.Oculus.FirstContact",
            "com.oculus.assistant")));

    private LibraryQuery() {}

    /**
     * Hidden apps show only under the Hidden filter, and nothing else does.
     *
     * <p>Difference from stock: stock's All leaves out apps from unknown sources
     * (they have their own list, behind a warning header). On Lineage nearly
     * every app is from an unknown source, so Betta's All keeps them; System
     * apps stay out of All, as stock's All has no system apps.
     */
    static boolean matches(AppEntry app, Filter filter) {
        if (filter == Filter.HIDDEN) return app.hidden;
        if (app.hidden) return false;
        switch (filter) {
            case META_APPS: return META_APP_PACKAGES.contains(app.packageName);
            case TUTORIALS: return TUTORIAL_PACKAGES.contains(app.packageName);
            case VR: return !app.system && app.vr;
            case FLAT: return !app.system && !app.vr;
            case SIDELOADED: return app.sideloaded();
            case STORE: return app.fromStore();
            case SYSTEM: return app.system;
            case ALL:
            default: return !app.system;
        }
    }

    /**
     * Stock's keyword search: the shown name contains the text, lowercased in
     * the device language or in US English. Betta also matches an app's own
     * name when the user renamed it. Stock does not trim; Betta ignores
     * leading and trailing spaces (an empty search shows everything, as stock's
     * closed search does).
     */
    static boolean matchesSearch(AppEntry app, String text) {
        if (text == null || text.trim().isEmpty()) return true;
        String t = text.trim();
        return contains(app.label, t) || (app.realLabel != null && contains(app.realLabel, t));
    }

    private static boolean contains(String name, String t) {
        return name.toLowerCase(Locale.getDefault()).contains(t.toLowerCase(Locale.getDefault()))
                || name.toLowerCase(Locale.US).contains(t.toLowerCase(Locale.US));
    }

    /** Apps to show: filtered, searched, sorted. A search always sorts Recent, as stock's does. */
    static List<AppEntry> apply(List<AppEntry> apps, Filter filter, Sort sort, String search) {
        boolean searching = search != null && !search.trim().isEmpty();
        List<AppEntry> out = new ArrayList<>();
        for (AppEntry app : apps) {
            if (matches(app, filter) && matchesSearch(app, search)) out.add(app);
        }
        sort(out, searching ? Sort.RECENT : sort);
        return out;
    }

    /**
     * Stock's sort: Recent is newest first by recent activity; A - Z compares
     * the shown names lowercased in the device language; Z - A is the A - Z
     * list reversed. The sort is stable (equal entries keep their order).
     */
    static void sort(List<AppEntry> apps, Sort sort) {
        if (sort == Sort.RECENT) {
            apps.sort(RECENCY);
            return;
        }
        apps.sort(Comparator.comparing(a -> a.label.toLowerCase(Locale.getDefault())));
        if (sort == Sort.Z_TO_A) Collections.reverse(apps);
    }

    /** Newest first. Never used (0) sorts last. */
    static final Comparator<AppEntry> RECENCY = (a, b) -> Long.compare(millis(b.recency()), millis(a.recency()));

    /**
     * Stock's recency compare reads a 10-digit time as seconds and scales it to
     * milliseconds, so a record kept in seconds sorts with ones kept in ms.
     */
    static long millis(long t) {
        return t >= 1_000_000_000L && t <= 9_999_999_999L ? t * 1000 : t;
    }
}
