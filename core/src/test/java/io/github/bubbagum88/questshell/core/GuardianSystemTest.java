package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.*;

import org.junit.Test;

public class GuardianSystemTest {
    private static GuardianSystem.Inputs in() {
        GuardianSystem.Inputs i = new GuardianSystem.Inputs();
        i.trackingReady = true;
        return i;
    }

    @Test public void noBoundaryMeansSetupWithItsModeBit() {
        GuardianSystem.Inputs i = in();
        i.setupMode = GuardianSystem.MODE_STATIONARY;
        int w = GuardianSystem.word1(i);
        assertTrue((w & GuardianState.SETUP_ACTIVE) != 0);
        assertTrue((w & GuardianState.SETUP_STATIONARY_START) != 0);
        assertEquals("stationaryStart", GuardianSystem.firstStep(w));
        i.setupMode = GuardianSystem.MODE_FORCED;
        assertEquals("defaultSetupStart", GuardianSystem.firstStep(GuardianSystem.word1(i)));
    }

    @Test public void notTrackingMeansNoSetupAndNoValid() {
        GuardianSystem.Inputs i = new GuardianSystem.Inputs();
        assertEquals(0, GuardianSystem.word1(i) & (GuardianState.SETUP_ACTIVE | GuardianState.GUARDIAN_VALID));
    }

    @Test public void outsideAndFarOutsideAreExclusive() {
        GuardianSystem.Inputs i = in();
        i.boundaryValid = true;
        i.outside = true;
        int w = GuardianSystem.word1(i);
        assertTrue((w & GuardianState.EXITED_BOUNDS) != 0);
        i.farOutside = true;
        i.needsVerify = true;
        w = GuardianSystem.word1(i);
        assertEquals(0, w & GuardianState.EXITED_BOUNDS);
        assertTrue((w & GuardianState.EXITED_BOUNDS_IN_BLACK) != 0);
        assertEquals("far outside never asks to verify", 0, w & GuardianState.SETUP_NEEDS_VERIFY);
    }

    @Test public void displayModesSetWord2() {
        GuardianSystem.Inputs i = in();
        i.displayMode = 3;
        assertEquals(GuardianState.W2_LOADING_DOTS | GuardianState.W2_SHOULD_PUSH_BLACK, GuardianSystem.word2(i));
        i.displayMode = 2;
        assertEquals(GuardianState.W2_SHOULD_PUSH_BLACK, GuardianSystem.word2(i));
    }

    @Test public void wakeIsLimitedToOncePer10sAndResets() {
        GuardianSystem.Waker k = new GuardianSystem.Waker();
        assertTrue(k.shouldWake(GuardianState.SETUP_ACTIVE, 0, 0));
        assertFalse(k.shouldWake(GuardianState.SETUP_ACTIVE, 0, 9_999));
        assertTrue(k.shouldWake(GuardianState.SETUP_ACTIVE, 0, 10_000));
        assertFalse(k.shouldWake(GuardianState.GUARDIAN_VALID, 0, 10_500));   // nothing needed: reset
        assertTrue(k.shouldWake(GuardianState.EXITED_BOUNDS, 0, 10_600));
    }

    @Test public void shellStateHoldsSetupFor15FramesThenInitialisesDialogs() {
        GuardianSystem.Shell sh = new GuardianSystem.Shell();
        int setup = GuardianState.SETUP_ACTIVE;
        assertEquals(GuardianSystem.ShellState.SETUP_ACTIVE, sh.frame(true, setup, 0, false));
        // Setup ends but the user is out of bounds: the hold-off runs out first.
        int out = GuardianState.EXITED_BOUNDS;
        GuardianSystem.ShellState s = null;
        for (int f = 0; f < GuardianSystem.Shell.HOLD_OFF_FRAMES; f++) s = sh.frame(true, out, 0, false);
        assertEquals(GuardianSystem.ShellState.INITIALIZING_DIALOGS, s);
    }

    @Test public void shellStateDormantAndPtod() {
        GuardianSystem.Shell sh = new GuardianSystem.Shell();
        assertEquals(GuardianSystem.ShellState.DORMANT, sh.frame(false, GuardianState.SETUP_ACTIVE, 0, false));
        assertEquals(GuardianSystem.ShellState.RESOLVING_DIALOGS, sh.frame(false, 0, 0, true));
        assertEquals(GuardianSystem.ShellState.PTOD_ACTIVE, sh.frame(true, GuardianState.PT_ONDEMAND, 0, false));
        assertFalse(GuardianSystem.Shell.overlayWants(GuardianSystem.ShellState.PTOD_ACTIVE, false));
        assertTrue(GuardianSystem.Shell.overlayWants(GuardianSystem.ShellState.SETUP_ACTIVE, false));
        assertFalse(GuardianSystem.Shell.overlayWants(GuardianSystem.ShellState.SETUP_ACTIVE, true));
    }
}
