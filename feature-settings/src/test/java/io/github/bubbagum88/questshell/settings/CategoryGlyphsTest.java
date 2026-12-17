package io.github.bubbagum88.questshell.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import java.util.HashSet;
import java.util.Set;

import org.junit.Test;

public class CategoryGlyphsTest {
    @Test
    public void everyCategoryHasItsOwnGlyph() {
        Set<String> seen = new HashSet<>();
        for (SettingsPages.Page<String> page : new SettingsPages<String>().home()) {
            String glyph = CategoryGlyphs.of(page.id);
            assertNotEquals(page.id, "\u2022", glyph);
            seen.add(glyph);
        }
        assertEquals(10, seen.size());
    }

    @Test
    public void unknownGetsADot() {
        assertEquals("\u2022", CategoryGlyphs.of("nope"));
        assertEquals("\u2022", CategoryGlyphs.of(null));
    }
}
