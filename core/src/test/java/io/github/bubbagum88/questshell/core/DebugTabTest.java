package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class DebugTabTest {
    @Test
    public void staysHiddenWithoutTheDeveloperSwitch() {
        DebugTab tab = new DebugTab(false);
        tab.profileHovered();
        assertFalse(tab.isShown());
    }

    @Test
    public void goesAwayOneSecondAfterThePointerLeaves() {
        DebugTab tab = new DebugTab(false);
        tab.setEnabled(true);
        tab.profileHovered();
        assertTrue(tab.isShown());
        tab.frame(999);
        assertFalse(tab.shouldDismiss());
        tab.frame(1);
        assertTrue(tab.shouldDismiss());
        tab.dismissed();
        assertFalse(tab.isShown());
    }

    @Test
    public void hoveringTheTabHoldsItAndLeavingRestartsTheCountdown() {
        DebugTab tab = new DebugTab(false);
        tab.setEnabled(true);
        tab.profileHovered();
        tab.frame(800);
        tab.tabHovered(true);
        tab.frame(5000);
        assertFalse(tab.shouldDismiss());
        tab.tabHovered(false);
        tab.frame(999);
        assertFalse(tab.shouldDismiss());
        tab.frame(1);
        assertTrue(tab.shouldDismiss());
    }

    @Test
    public void automationWaitsFiveSeconds() {
        DebugTab tab = new DebugTab(true);
        tab.setEnabled(true);
        tab.profileHovered();
        tab.frame(4999);
        assertFalse(tab.shouldDismiss());
        tab.frame(1);
        assertTrue(tab.shouldDismiss());
    }

    @Test
    public void pinnedStaysOutAndUnpinningCountsDown() {
        DebugTab tab = new DebugTab(false);
        tab.setPinned(true);
        tab.setEnabled(true);
        assertTrue(tab.isShown());
        tab.frame(10_000);
        assertFalse(tab.shouldDismiss());
        tab.setPinned(false);
        tab.frame(1000);
        assertTrue(tab.shouldDismiss());
    }

    @Test
    public void switchingOffHidesAtOnce() {
        DebugTab tab = new DebugTab(false);
        tab.setEnabled(true);
        tab.profileHovered();
        tab.setEnabled(false);
        assertFalse(tab.isShown());
    }

    @Test
    public void readoutOnFirstFrameThenEvery2013Ms() {
        DebugTab tab = new DebugTab(false);
        tab.setEnabled(true);
        tab.setPinned(true);
        assertTrue(tab.frame(16));
        assertFalse(tab.frame(2013));
        assertTrue(tab.frame(1));
    }
}
