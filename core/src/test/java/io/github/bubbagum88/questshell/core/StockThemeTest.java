package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/**
 * Lineage's default theme is the v50 shell's newer dark set (quest1-DECOMP spec 58); Betta Classic keeps
 * main's colors.xml values. Neither may drift.
 */
public class StockThemeTest {
    @Test public void defaultIsTheDecompTheme() {
        assertEquals(Themes.DEFAULT_ID, Themes.STOCK_DARK.id);
        assertEquals(Themes.STOCK_DARK, Themes.byId(null));
    }

    @Test public void darkMatchesTheNewerV50Set() {   // quest1-DECOMP spec 58 sections 2-3
        Theme t = Themes.STOCK_DARK;
        assertEquals(0xFF1C2B33, t.bg);          // panel background
        assertEquals(0xFF283943, t.surface);     // dialog background
        assertEquals(0xFFF1F4F7, t.text);        // primary text
        assertEquals(0x99FFFFFF, t.textMuted);   // secondary: white 60 %
        assertEquals(0xFF0064E0, t.accent);      // primary button
        assertEquals(0xFF0082FB, t.focusRing);   // accent, selected outline
        assertEquals(0xFFB92328, t.danger);      // negative fill
        assertEquals(20, t.radiusPanel);
        assertEquals(12, t.radiusTile);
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
