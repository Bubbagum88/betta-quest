package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** The default theme is main's stock look: its values are the ones in colors.xml and must not drift. */
public class StockThemeTest {
    @Test public void defaultIsTheStockTheme() {
        assertEquals(Themes.DEFAULT_ID, Themes.DAYLIGHT.id);
        assertEquals("Betta Classic", Themes.DAYLIGHT.name);
        assertEquals(Themes.DAYLIGHT, Themes.byId(null));
    }

    @Test public void coloursMatchColorsXml() {
        Theme t = Themes.DAYLIGHT;
        assertEquals(0xFFF1F5F9, t.bg);
        assertEquals(0xFF0F172A, t.text);
        assertEquals(0xFF64748B, t.textMuted);
        assertEquals(0xFF2563EB, t.accent);
        assertEquals(0xFFE2E8F0, t.tileBg);
        assertEquals(0xD9F1F5F9, t.dockBg);
        assertEquals(0xFFDC2626, t.danger);
    }
}
