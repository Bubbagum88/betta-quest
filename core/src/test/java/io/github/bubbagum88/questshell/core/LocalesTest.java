package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LocalesTest {
    @Test
    public void onlyListedTagsAreAllowed() {
        assertTrue(Locales.allowed("de-DE"));
        assertFalse(Locales.allowed("de"));
        assertFalse(Locales.allowed("en-US; reboot"));
        assertFalse(Locales.allowed(""));
    }

    @Test
    public void readsAPropertyValue() {
        assertEquals("en-US", Locales.normalise("en_US"));
        assertEquals("zh-TW", Locales.normalise(" zh-TW\n"));
        assertNull(Locales.normalise("xx_YY"));
        assertNull(Locales.normalise(null));
    }

    @Test
    public void tagsAreNotRepeated() {
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String[] row : Locales.ALL) assertTrue(row[1], seen.add(row[1]));
    }
}
