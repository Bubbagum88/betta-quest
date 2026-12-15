package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ThemeApplyTest {
    @Test
    public void stockRolesMapToTheThemeAndOthersStay() {
        Theme t = Themes.HARBOR;
        assertEquals(t.text, ThemeApply.map(1, 1, 2, 3, t));
        assertEquals(t.textMuted, ThemeApply.map(2, 1, 2, 3, t));
        assertEquals(t.accent, ThemeApply.map(3, 1, 2, 3, t));
        assertEquals(0xFF00FF00, ThemeApply.map(0xFF00FF00, 1, 2, 3, t));
    }

    @Test
    public void stockFillsMapToTheThemeAndOthersStay() {
        Theme t = Themes.HARBOR;
        assertEquals(t.dockBg, ThemeApply.mapFill(1, 1, 2, 3, t));
        assertEquals(t.tileBg, ThemeApply.mapFill(2, 1, 2, 3, t));
        assertEquals(t.accent, ThemeApply.mapFill(3, 1, 2, 3, t));
        assertEquals(7, ThemeApply.mapFill(7, 1, 2, 3, t));
    }
}
