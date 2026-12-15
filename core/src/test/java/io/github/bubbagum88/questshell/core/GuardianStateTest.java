package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.*;

import org.junit.Test;

public class GuardianStateTest {
    @Test public void needsVerifyIsBit0x100() {
        assertEquals(0x100, GuardianState.SETUP_NEEDS_VERIFY);
        assertTrue(new GuardianState(0x100).needsConfirm());
    }

    @Test public void needsVerifyCountsAsSetupActive() {
        assertTrue(new GuardianState(GuardianState.SETUP_NEEDS_VERIFY).setupActive());
        assertFalse(new GuardianState(GuardianState.GUARDIAN_VALID).setupActive());
    }

    @Test public void validAndVisibleAloneNeedNoAction() {
        assertFalse(new GuardianState(GuardianState.GUARDIAN_VALID
                | GuardianState.GUARDIAN_VISIBLE | GuardianState.ROOM_SCALE_ACTIVE).userMustAct());
    }

    @Test public void everyUserMustActBitIsDetected() {
        int[] bits = {GuardianState.SETUP_ACTIVE, GuardianState.EXITED_BOUNDS,
                GuardianState.EXITED_BOUNDS_IN_BLACK, GuardianState.PT_WARNING,
                GuardianState.SETUP_NEEDS_VERIFY, GuardianState.PT_ONDEMAND,
                GuardianState.SURFACE_SETUP_ACTIVE};
        for (int b : bits) assertTrue(Integer.toHexString(b), new GuardianState(b).userMustAct());
    }
}
