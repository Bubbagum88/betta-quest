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

    @Test public void focusHeldUntilLastFocusFlowEnds() {
        c.activate(OverlayFlow.KEYBOARD);
        c.activate(OverlayFlow.EXCLUSIVE_DIALOG);
        c.deactivate(OverlayFlow.KEYBOARD);
        assertTrue(c.hasInputFocus());
        c.deactivate(OverlayFlow.EXCLUSIVE_DIALOG);
        assertFalse(c.hasInputFocus());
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
