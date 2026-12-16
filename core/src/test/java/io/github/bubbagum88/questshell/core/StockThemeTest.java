package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/**
 * Lineage's default theme is the v50 shell's colour roles (docs/STYLE-VALUES.md); Betta Classic keeps
 * main's colors.xml values. Neither may drift.
 */
public class StockThemeTest {
    @Test public void defaultIsTheDecompTheme() {
        assertEquals(Themes.DEFAULT_ID, Themes.STOCK_DARK.id);
        assertEquals(Themes.STOCK_DARK, Themes.byId(null));
    }

    @Test public void darkMatchesStyleValues() {
        Theme t = Themes.STOCK_DARK;
        assertEquals(0xFF2D2D2D, t.bg);          // panel: gray 80
        assertEquals(0xFF3B3B3B, t.surface);     // card: gray 70
        assertEquals(0xFF232323, t.sidebar);     // side panel: gray 90
        assertEquals(0xFFF0F0F0, t.text);        // primary text: gray 10
        assertEquals(0x99FFFFFF, t.textMuted);   // secondary: white 60 %
        assertEquals(0xFF024ABE, t.accent);      // primary / selected: blue 70
        assertEquals(0xFF317CF2, t.focusRing);   // selected outline: blue 50
        assertEquals(0xFFB01717, t.danger);      // danger: red 70
        assertEquals(20, t.radiusPanel);
        assertEquals(8, t.radiusTile);
    }

    @Test public void classicMatchesColorsXml() {
        Theme t = Themes.DAYLIGHT;
        assertEquals("Betta Classic", t.name);
        assertEquals(0xFFF1F5F9, t.bg);
        assertEquals(0xFF0F172A, t.text);
        assertEquals(0xFF64748B, t.textMuted);
        assertEquals(0xFF2563EB, t.accent);
        assertEquals(0xFFE2E8F0, t.tileBg);
        assertEquals(0xD9F1F5F9, t.dockBg);
        assertEquals(0xFFDC2626, t.danger);
    }
}
