package io.github.bubbagum88.questshell.settings;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Settings' categories, their sections, and search. Arranged like the v50
 * stock panel (quest1-DECOMP spec 59 section 5, read from the decompiled
 * panel): the first page is a grid of categories; opening one shows its
 * sections in a side nav, one section at a time. Search matches section
 * titles first, then keywords, each group in grid order. Pure Java, so it is
 * tested without a device; {@code S} is whatever a section is ({@link
 * SettingsSection} in the app, a string in tests).
 *
 * <p>Spec 08's fourteen page ids are still accepted everywhere (when adding a
 * section and in links); {@link #LEGACY} says which category each now lives
 * in, so links released with them keep working.
 */
final class SettingsPages<S> {
    /** One grid tile (a category). Ids never change once released (spec 08, links). */
    static final class Page<S> {
        final String id;
        final String title;
        final List<Entry<S>> entries = new ArrayList<>();

        Page(String id, String title) {
            this.id = id;
            this.title = title;
        }

        /**
         * The line under the title on the grid tile: the first three section
         * titles, as Betta's own summary of what is inside.
         */
        String subtitle() {
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < entries.size() && i < 3; i++) {
                if (i > 0) out.append(", ");
                out.append(entries.get(i).title);
            }
            return out.toString();
        }
    }

    /** A section in a category, with the words search also matches. */
    static final class Entry<S> {
        final Page<S> page;
        final String id;
        final String title;
        final List<String> keywords;
        final S section;
        /** The spec 08 page it was added under (its own category id when none). */
        final String from;

        Entry(Page<S> page, String id, String title, List<String> keywords, S section, String from) {
            this.page = page;
            this.id = id;
            this.title = title;
            this.keywords = keywords;
            this.section = section;
            this.from = from;
        }

        /** "Category › Section", as a search result shows it. */
        String path() {
            return page.title + " › " + title;
        }

        /** The link path that opens it: {@code category/section}. */
        String link() {
            return page.id + "/" + id;
        }
    }

    /**
     * The grid, in the stock grid's order (System first, then Wi-Fi, Guardian,
     * Personalization, Storage, Apps, Notifications, Devices, Accessibility,
     * Privacy). Stock's
     * account, cloud and help tiles are dropped (spec 24's drop list); tiles
     * for hardware the Quest 1 lacks are left out. Every category is shown,
     * even one with no sections yet (isaac, 2026-12-04: no hidden tiles).
     */
    static final String[][] HOME = {
            {"system", "System"},
            {"network", "Wi-Fi"},
            {"guardian", "Guardian"},
            {"personalization", "Personalization"},
            {"storage", "Storage"},
            {"apps", "Apps"},
            {"notifications", "Notifications"},
            {"devices", "Devices"},
            {"accessibility", "Accessibility"},
            {"privacy", "Privacy"},
    };

    /**
     * Spec 08's page ids and the category each moved to, in the order its
     * sections are listed inside that category (stock's System side nav runs
     * display, sound, language and developer, backup, power, about).
     */
    static final String[][] LEGACY = {
            {"display", "system"},
            {"sound", "system"},
            {"system", "system"},
            {"backup", "system"},
            {"power", "system"},
            {"network", "network"},
            {"guardian", "guardian"},
            {"environment", "personalization"},
            {"customization", "personalization"},
            {"storage", "storage"},
            {"apps", "apps"},
            {"notifications", "notifications"},
            {"bluetooth", "devices"},
            {"controllers", "devices"},
            {"telemetry", "privacy"},
    };

    private final List<Page<S>> pages = new ArrayList<>();

    SettingsPages() {
        for (String[] page : HOME) pages.add(new Page<>(page[0], page[1]));
    }

    /** The category a category id or spec 08 page id belongs to, or null. */
    static String categoryOf(String id) {
        for (String[] l : LEGACY) if (l[0].equals(id)) return l[1];
        for (String[] h : HOME) if (h[0].equals(id)) return h[0];
        return null;
    }

    /** Where {@code from} sorts inside its category: its place in {@link #LEGACY}. */
    private static int rank(String from) {
        for (int i = 0; i < LEGACY.length; i++) if (LEGACY[i][0].equals(from)) return i;
        return LEGACY.length;
    }

    /**
     * Adds a section under a category id or a spec 08 page id; throws for an
     * id that is neither. Inside a category, sections from the same spec 08
     * page stay together in {@link #LEGACY} order, each in the order added.
     */
    SettingsPages<S> add(String pageId, String id, String title, S section, String... keywords) {
        String category = categoryOf(pageId);
        Page<S> page = category == null ? null : page(category);
        if (page == null) throw new IllegalArgumentException("no settings page " + pageId);
        Entry<S> entry = new Entry<>(page, id, title, Arrays.asList(keywords), section, pageId);
        int at = page.entries.size();
        while (at > 0 && rank(page.entries.get(at - 1).from) > rank(pageId)) at--;
        page.entries.add(at, entry);
        return this;
    }

    Page<S> page(String id) {
        for (Page<S> page : pages) if (page.id.equals(id)) return page;
        return null;
    }

    /** The categories the grid shows: all of them, in grid order. */
    List<Page<S>> home() {
        return Collections.unmodifiableList(pages);
    }

    /**
     * Sections matching {@code query} anywhere, ignoring case: title matches
     * (those starting with the query first), then matches in the category's
     * title, then keyword matches, each in home order. Empty for an empty query.
     */
    List<Entry<S>> search(String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return Collections.emptyList();
        List<Entry<S>> byTitle = new ArrayList<>();
        List<Entry<S>> byPrefix = new ArrayList<>();
        List<Entry<S>> byPage = new ArrayList<>();
        List<Entry<S>> byKeyword = new ArrayList<>();
        for (Page<S> page : pages) {
            for (Entry<S> entry : page.entries) {
                String title = entry.title.toLowerCase(Locale.ROOT);
                if (title.startsWith(q)) {
                    byPrefix.add(entry);
                } else if (title.contains(q)) {
                    byTitle.add(entry);
                } else if (page.title.toLowerCase(Locale.ROOT).contains(q)) {
                    byPage.add(entry);
                } else {
                    for (String keyword : entry.keywords) {
                        if (keyword.toLowerCase(Locale.ROOT).contains(q)) {
                            byKeyword.add(entry);
                            break;
                        }
                    }
                }
            }
        }
        byPrefix.addAll(byTitle);
        byPrefix.addAll(byPage);
        byPrefix.addAll(byKeyword);
        return byPrefix;
    }

    /**
     * The entry for a link path {@code page} or {@code page/section}, where
     * {@code page} is a category id or a spec 08 page id: the first section
     * of that category (or, for an old page id that is not a category, the
     * first section added under it) for a page alone, the
     * named section for both. A path that is only a section id also finds it
     * (stock links name the section alone: {@code settings/display}). Null
     * when nothing matches.
     */
    Entry<S> find(String path) {
        if (path == null || path.isEmpty()) return null;
        String[] parts = path.split("/", 2);
        String category = categoryOf(parts[0]);
        Page<S> page = category == null ? null : page(category);
        if (page != null) {
            if (parts.length == 1) {
                if (page.id.equals(parts[0])) return page.entries.isEmpty() ? null : page.entries.get(0);
                for (Entry<S> entry : page.entries) if (entry.from.equals(parts[0])) return entry;
                return null;
            }
            for (Entry<S> entry : page.entries) if (entry.id.equals(parts[1])) return entry;
            return null;
        }
        if (parts.length == 1) {
            for (Page<S> p : pages) for (Entry<S> entry : p.entries) if (entry.id.equals(parts[0])) return entry;
        }
        return null;
    }
}
