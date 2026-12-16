package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.Test;

public class ThemesTest {
    @Test
    public void unknownOrMissingIdFallsBackToTheDefault() {
        assertSame(Themes.STOCK_DARK, Themes.byId(null));
        assertSame(Themes.STOCK_DARK, Themes.byId("nope"));
        assertSame(Themes.DAYLIGHT, Themes.byId("daylight"));
        assertSame(Themes.HARBOR, Themes.byId("harbor"));
    }

    @Test
    public void idsAreUnique() {
        Set<String> ids = new HashSet<>();
        for (Theme t : Themes.all()) assertTrue(t.id, ids.add(t.id));
    }

    @Test
    public void textStaysReadableOnLens() {
        for (Theme t : Themes.all()) assertTrue(t.id, t.bodySp >= 16);
    }

    @Test
    public void textContrastsWithItsSurfaces() {
        for (Theme t : Themes.all()) {
            assertTrue(t.id + " text/surface", contrast(t.text, t.surface) >= 4.5);
            assertTrue(t.id + " accentOn/accent", contrast(t.accentOn, t.accent) >= 4.5);
        }
    }

    @Test
    public void harborDiffersFromDaylight() {
        assertNotEquals(Themes.DAYLIGHT.bg, Themes.HARBOR.bg);
        assertEquals("Harbor", Themes.HARBOR.name);
    }

    private static double lum(int c) {
        double[] v = {(c >> 16 & 255) / 255.0, (c >> 8 & 255) / 255.0, (c & 255) / 255.0};
        for (int i = 0; i < 3; i++) v[i] = v[i] <= 0.03928 ? v[i] / 12.92 : Math.pow((v[i] + 0.055) / 1.055, 2.4);
        return 0.2126 * v[0] + 0.7152 * v[1] + 0.0722 * v[2];
    }

    private static double contrast(int a, int b) {
        double x = lum(a), y = lum(b);
        return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
    }
}
