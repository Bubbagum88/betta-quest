package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;

import org.junit.Test;

public class OverlayFlowControllerTest {
    private final List<String> events = new ArrayList<>();
    private final OverlayFlowController c = new OverlayFlowController(
            new HashSet<>(Arrays.asList("com.oculus.vrshell", "io.github.bubbagum88.betta")),
            new OverlayFlowController.Listener() {
                public void onFlowChanged(OverlayFlow f, boolean a) { events.add(f + (a ? "+" : "-")); }
                public void onInputFocusChanged(boolean f) { events.add("focus=" + f); }
                public void onReset(OverlayFlowController.ResetReason r) { events.add("reset=" + r); }
                public void onCue(OverlayFlowController.Cue cue) { events.add("cue=" + cue); }
            });

    @Test public void exclusiveDialogTakesFocusAndReleasesIt() {
        c.activate(OverlayFlow.EXCLUSIVE_DIALOG);
        assertTrue(c.hasInputFocus());
        c.deactivate(OverlayFlow.EXCLUSIVE_DIALOG);
        assertFalse(c.hasInputFocus());
        assertEquals(Arrays.asList("EXCLUSIVE_DIALOG+", "focus=true",
                "EXCLUSIVE_DIALOG-", "focus=false"), events);
    }

    @Test public void nonModalNeverTakesFocus() {
        c.activate(OverlayFlow.NON_MODAL);
        assertFalse(c.hasInputFocus());
        assertEquals(Arrays.asList("NON_MODAL+"), events);
    }

    @Test public void oneFlowAtATime() {
        c.activate(OverlayFlow.KEYBOARD);
        c.activate(OverlayFlow.NON_MODAL);
        assertEquals(OverlayFlow.NON_MODAL, c.current());
        assertFalse(c.isActive(OverlayFlow.KEYBOARD));
        assertFalse(c.hasInputFocus());
        assertEquals(Arrays.asList("KEYBOARD+", "focus=true", "KEYBOARD-", "NON_MODAL+", "focus=false"), events);
        assertFalse(c.deactivate(OverlayFlow.KEYBOARD));
    }

    @Test public void routingTriesGuardianThenKeyboardThenDesktop() {
        assertEquals(OverlayFlow.GUARDIAN, c.route("g", u -> u.equals("g"), u -> true));
        assertEquals(OverlayFlow.KEYBOARD, c.route("k", u -> false, u -> u.equals("k")));
        events.clear();
        assertEquals(OverlayFlow.DESKTOP, c.route("x", u -> false, u -> false));
        assertTrue(events.contains("cue=APPEAR"));
        events.clear();
        c.route("y", u -> false, u -> false);
        assertFalse(events.contains("cue=APPEAR"));   // desktop already up: no second cue
    }

    @Test public void homeButtonDismissesUnlessGuardianIsUp() {
        c.onForegroundPackage("com.example.game");
        c.activate(OverlayFlow.GUARDIAN);
        assertFalse(c.onHomeButton());
        assertTrue(c.isActive(OverlayFlow.GUARDIAN));
        c.activate(OverlayFlow.DESKTOP);
        events.clear();
        assertTrue(c.onHomeButton());
        assertNull(c.current());
        assertNull(c.primaryPackage());
        assertEquals(Arrays.asList("DESKTOP-", "focus=false", "reset=RESUME_PRIMARY", "cue=DISMISS"), events);
    }

    @Test public void anotherAppResetsTheOverlay() {
        c.onPrimaryPackage("a", false, false, false);
        c.activate(OverlayFlow.DESKTOP);
        events.clear();
        assertFalse(c.onPrimaryPackage("a", false, false, false));
        assertTrue(c.isActive(OverlayFlow.DESKTOP));
        assertTrue(c.onPrimaryPackage("b", false, true, false));
        assertNull(c.current());
        assertEquals("b", c.primaryPackage());
        assertTrue(events.contains("reset=PRIMARY_CHANGED_IMMERSIVE"));
        c.activate(OverlayFlow.DESKTOP);
        assertTrue(c.onPrimaryPackage("c", false, false, true));   // silent: no reset
        assertTrue(c.isActive(OverlayFlow.DESKTOP));
        assertEquals("b", c.primaryPackage());
    }

    @Test public void repeatedActivateAndDeactivateAreNoOps() {
        assertTrue(c.activate(OverlayFlow.GUARDIAN));
        assertFalse(c.activate(OverlayFlow.GUARDIAN));
        assertTrue(c.deactivate(OverlayFlow.GUARDIAN));
        assertFalse(c.deactivate(OverlayFlow.GUARDIAN));
    }

    @Test public void systemSurfacesDoNotReplacePrimaryPackage() {
        c.onForegroundPackage("com.example.game");
        c.onForegroundPackage("com.oculus.vrshell");
        c.onForegroundPackage(null);
        assertEquals("com.example.game", c.primaryPackage());
    }

    @Test public void guardianStateDrivesTheGuardianFlow() {
        assertTrue(c.onGuardianState(new GuardianState(GuardianState.SETUP_NEEDS_VERIFY
                | GuardianState.GUARDIAN_VALID | GuardianState.ROOM_SCALE_ACTIVE)));
        assertTrue(c.isActive(OverlayFlow.GUARDIAN));
        assertFalse(c.onGuardianState(new GuardianState(GuardianState.SETUP_NEEDS_VERIFY)));
        assertTrue(c.onGuardianState(new GuardianState(GuardianState.GUARDIAN_VALID)));
        assertFalse(c.isActive(OverlayFlow.GUARDIAN));
    }
}
