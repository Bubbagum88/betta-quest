package io.github.bubbagum88.questshell.settings;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Settings' pages and search (spec 08). Home lists the pages in a fixed
 * order; a page lists its sections; search matches section titles first,
 * then keywords, each group in home order. Pure Java, so it is tested
 * without a device; {@code S} is whatever a section is ({@link
 * SettingsSection} in the app, a string in tests).
 */
final class SettingsPages<S> {
    /** One home tile. Ids never change once released (spec 08, links). */
    static final class Page<S> {
        final String id;
        final String title;
        final List<Entry<S>> entries = new ArrayList<>();

        Page(String id, String title) {
            this.id = id;
            this.title = title;
        }
    }

    /** A section on a page, with the words search also matches. */
    static final class Entry<S> {
        final Page<S> page;
        final String id;
        final String title;
        final List<String> keywords;
        final S section;

        Entry(Page<S> page, String id, String title, List<String> keywords, S section) {
            this.page = page;
            this.id = id;
            this.title = title;
            this.keywords = keywords;
            this.section = section;
        }

        /** "Page › Section", as a search result shows it. */
        String path() {
            return page.title + " › " + title;
        }
    }

    /**
     * Spec 08's home order. Every page is on home, even one with no sections
     * yet (isaac, 2026-12-04: no hidden tiles); it says so when opened.
     */
    static final String[][] HOME = {
            {"network", "Wi-Fi and network"},
            {"bluetooth", "Bluetooth and devices"},
            {"display", "Display"},
            {"sound", "Sound"},
            {"controllers", "Controllers and hands"},
            {"guardian", "Guardian"},
            {"apps", "Apps"},
            {"storage", "Storage"},
            {"environment", "Environment"},
            {"power", "Power"},
            {"system", "System"},
            {"telemetry", "Telemetry"},
            {"customization", "Customization"},
            {"backup", "Backup"},
    };

    private final List<Page<S>> pages = new ArrayList<>();

    SettingsPages() {
        for (String[] page : HOME) pages.add(new Page<>(page[0], page[1]));
    }

    /** Adds a section to a page; throws for a page id not in {@link #HOME}. */
    SettingsPages<S> add(String pageId, String id, String title, S section, String... keywords) {
        Page<S> page = page(pageId);
        if (page == null) throw new IllegalArgumentException("no settings page " + pageId);
        page.entries.add(new Entry<>(page, id, title, Arrays.asList(keywords), section));
        return this;
    }

    Page<S> page(String id) {
        for (Page<S> page : pages) if (page.id.equals(id)) return page;
        return null;
    }

    /** The pages home shows: all of them, in home order. */
    List<Page<S>> home() {
        return Collections.unmodifiableList(pages);
    }

    /**
     * Sections matching {@code query} anywhere, ignoring case: title matches,
     * then keyword matches, each in home order. Empty for an empty query.
     */
    List<Entry<S>> search(String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return Collections.emptyList();
        List<Entry<S>> byTitle = new ArrayList<>();
        List<Entry<S>> byKeyword = new ArrayList<>();
        for (Page<S> page : pages) {
            for (Entry<S> entry : page.entries) {
                if (entry.title.toLowerCase(Locale.ROOT).contains(q)) {
                    byTitle.add(entry);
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
        byTitle.addAll(byKeyword);
        return byTitle;
    }

    /**
     * The entry for a link path {@code page} or {@code page/section}
     * (spec 08: {@code settings/<page>/<section>}): the page's first section
     * for a page alone, null for an unknown id.
     */
    Entry<S> find(String path) {
        if (path == null) return null;
        String[] parts = path.split("/", 2);
        Page<S> page = page(parts[0]);
        if (page == null || page.entries.isEmpty()) return null;
        if (parts.length == 1) return page.entries.get(0);
        for (Entry<S> entry : page.entries) if (entry.id.equals(parts[1])) return entry;
        return null;
    }
}
