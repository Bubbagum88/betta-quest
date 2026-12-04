package io.github.bubbagum88.questshell.settings;

import static org.junit.Assert.assertEquals;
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
                .add("display", "backlight", "Backlight", "BL", "screen")
                .add("display", "brightness", "Brightness", "BR", "screen");
    }

    private static List<String> sections(List<SettingsPages.Entry<String>> entries) {
        List<String> out = new ArrayList<>();
        for (SettingsPages.Entry<String> e : entries) out.add(e.section);
        return out;
    }

    @Test
    public void homeShowsEveryPageInSpecOrder() {
        List<SettingsPages.Page<String>> home = pages().home();
        assertEquals(14, home.size());
        assertEquals("network", home.get(0).id);
        assertEquals("display", home.get(2).id);
        assertEquals("backup", home.get(13).id);
        assertTrue(home.get(13).entries.isEmpty());
    }

    @Test
    public void titleMatchesComeBeforeKeywordMatches() {
        // "light" is Status LED's keyword and Backlight's title.
        assertEquals(List.of("BL", "LED"), sections(pages().search("LIGHT")));
    }

    @Test
    public void matchesWithinAGroupFollowHomeOrder() {
        assertEquals(List.of("BL", "BR"), sections(pages().search("screen")));
    }

    @Test
    public void emptyQueryFindsNothing() {
        assertTrue(pages().search("  ").isEmpty());
    }

    @Test
    public void linksFindAPageOrASection() {
        assertEquals("BL", pages().find("display").section);
        assertEquals("BR", pages().find("display/brightness").section);
        assertNull(pages().find("display/none"));
        assertNull(pages().find("nowhere"));
        assertNull(pages().find("backup"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void unknownPageIsRefused() {
        new SettingsPages<String>().add("nowhere", "x", "X", "X");
    }

    @Test
    public void resultPathNamesPageAndSection() {
        assertEquals("Display › Backlight", pages().search("backlight").get(0).path());
    }
}
