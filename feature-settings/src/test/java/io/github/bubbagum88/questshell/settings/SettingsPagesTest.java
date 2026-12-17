package io.github.bubbagum88.questshell.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

public class SettingsPagesTest {
    private static SettingsPages<String> pages() {
        return new SettingsPages<String>()
                .add("customization", "led", "Status LED", "LED", "light")
                .add("network", "adb", "Wireless adb", "ADB", "debugging", "wifi")
                .add("system", "about", "About", "ABOUT", "version")
                .add("display", "backlight", "Backlight", "BL", "screen")
                .add("display", "brightness", "Brightness", "BR", "screen")
                .add("telemetry", "meta", "Telemetry", "TEL", "privacy");
    }

    private static List<String> sections(List<SettingsPages.Entry<String>> entries) {
        List<String> out = new ArrayList<>();
        for (SettingsPages.Entry<String> e : entries) out.add(e.section);
        return out;
    }

    @Test
    public void searchRanksPrefixThenTitleThenCategoryThenKeyword() {
        SettingsPages<String> p = new SettingsPages<String>()
                .add("system", "a", "Backlight", "A", "zzz")
                .add("system", "b", "Light mode", "B", "zzz")
                .add("storage", "c", "Anything", "C", "light")
                .add("system", "d", "Sys", "D", "zzz");
        assertEquals(List.of("B", "A", "C"), sections(p.search("light")));
        assertEquals(List.of("A", "B", "D"), sections(p.search("system")));
    }

    @Test
    public void gridShowsEveryCategoryInStockOrder() {
        List<SettingsPages.Page<String>> home = pages().home();
        assertEquals(10, home.size());
        assertEquals("system", home.get(0).id);
        assertEquals("network", home.get(1).id);
        assertEquals("accessibility", home.get(8).id);
        assertEquals("privacy", home.get(9).id);
        assertTrue(pages().page("guardian").entries.isEmpty());
    }

    @Test
    public void oldPagesLandInTheirCategory() {
        SettingsPages<String> p = pages();
        assertEquals("TEL", p.page("privacy").entries.get(0).section);
        assertEquals("LED", p.page("personalization").entries.get(0).section);
    }

    @Test
    public void insideACategoryDisplayComesBeforeTheOldSystemPage() {
        // About was added before the display sections, but stock's System nav lists display first.
        assertEquals(List.of("BL", "BR", "ABOUT"), sections(pages().page("system").entries));
    }

    @Test
    public void everyOldPageIdHasACategory() {
        String[] old = {"network", "bluetooth", "display", "sound", "controllers", "guardian", "apps",
                "storage", "environment", "power", "system", "telemetry", "customization", "backup"};
        for (String id : old) assertNotNull(id, SettingsPages.categoryOf(id));
    }

    @Test
    public void subtitleNamesTheFirstSections() {
        assertEquals("Backlight, Brightness, About", pages().page("system").subtitle());
        assertEquals("", pages().page("guardian").subtitle());
    }

    @Test
    public void titleMatchesComeBeforeKeywordMatches() {
        // "light" is Status LED's keyword and Backlight's title.
        assertEquals(List.of("BL", "LED"), sections(pages().search("LIGHT")));
    }

    @Test
    public void matchesWithinAGroupFollowGridOrder() {
        assertEquals(List.of("BL", "BR"), sections(pages().search("screen")));
    }

    @Test
    public void emptyQueryFindsNothing() {
        assertTrue(pages().search("  ").isEmpty());
    }

    @Test
    public void linksFindACategoryAnOldPageOrASection() {
        SettingsPages<String> p = pages();
        assertEquals("BL", p.find("system").section);       // a category: its first section
        assertEquals("BL", p.find("display").section);      // an old page: its first section
        assertEquals("TEL", p.find("telemetry").section);
        assertEquals("BR", p.find("display/brightness").section);
        assertEquals("BR", p.find("system/brightness").section);
        assertEquals("BR", p.find("brightness").section);   // stock style: the section alone
        assertNull(p.find("display/none"));
        assertNull(p.find("nowhere"));
        assertNull(p.find("backup"));
        assertNull(p.find("guardian"));
        assertNull(p.find(""));
    }

    @Test
    public void linkRoundTrips() {
        SettingsPages<String> p = pages();
        SettingsPages.Entry<String> e = p.find("display/brightness");
        assertEquals("system/brightness", e.link());
        assertEquals(e, p.find(e.link()));
    }

    @Test(expected = IllegalArgumentException.class)
    public void unknownPageIsRefused() {
        new SettingsPages<String>().add("nowhere", "x", "X", "X");
    }

    @Test
    public void resultPathNamesCategoryAndSection() {
        assertEquals("System › Backlight", pages().search("backlight").get(0).path());
    }

    @Test
    public void catalogueAndTweakPagesAllHaveACategory() {
        for (SettingCatalogue.Group g : SettingCatalogue.groups()) assertNotNull(g.page, SettingsPages.categoryOf(g.page));
    }
}
