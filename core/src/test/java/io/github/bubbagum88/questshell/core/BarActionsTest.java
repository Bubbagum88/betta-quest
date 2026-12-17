package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BarActionsTest {
    @Test
    public void statusButtonsToggleTheirPanel() {
        assertEquals(BarActions.Press.FOREGROUND, BarActions.statusButton(true, false));
        assertEquals(BarActions.Press.FOREGROUND, BarActions.statusButton(true, true));
        assertEquals(BarActions.Press.BACKGROUND, BarActions.statusButton(false, true));
        assertEquals(BarActions.Press.OPEN, BarActions.statusButton(false, false));
    }

    @Test
    public void dragNeedsAStillHold() {
        assertFalse(BarActions.dragStarts(299, 300, false, false));
        assertTrue(BarActions.dragStarts(300, 300, false, false));
        assertFalse(BarActions.dragStarts(400, 300, true, false));
        assertFalse(BarActions.dragStarts(400, 300, false, true));
        assertTrue(BarActions.dragStarts(175, 175, false, false));
        // out-of-range settings fall back to 300
        assertFalse(BarActions.dragStarts(200, 100, false, false));
        assertEquals(300, BarActions.clampHold(500));
        assertEquals(300, BarActions.clampHold(100));
    }

    @Test
    public void dropUnpinsOnlyAwayFromTheBar() {
        assertTrue(BarActions.dropUnpins(true, 0.79f, true));
        assertFalse(BarActions.dropUnpins(true, 0.8f, true));
        assertFalse(BarActions.dropUnpins(false, 0.1f, true));
        assertFalse(BarActions.dropUnpins(true, 0.1f, false));
    }

    @Test
    public void twoPanelsOpenTheAppMenu() {
        assertFalse(BarActions.opensAppMenu(1));
        assertTrue(BarActions.opensAppMenu(2));
    }
}
