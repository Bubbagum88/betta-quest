package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GuardianRequestTest {

    private static GuardianRequest.Action of(String uri) {
        return GuardianRequest.of(Route.parse(uri));
    }

    @Test public void wordsFromTheRead() {
        assertEquals(GuardianRequest.Action.ROOMSCALE_SETUP, of("systemux://guardian/roomscale-setup"));
        assertEquals(GuardianRequest.Action.STATIONARY_SETUP, of("systemux://guardian/stationary-setup"));
        assertEquals(GuardianRequest.Action.ADJUST_SETUP, of("systemux://guardian/adjust-setup?x=1"));
        assertEquals(GuardianRequest.Action.UPDATE_STATE, of("systemux://guardian/update_state"));
        assertEquals(GuardianRequest.Action.DRAW_COUCH, of("systemux://guardian/drawCouch"));
        assertEquals(GuardianRequest.Action.SETUP, of("systemux://guardian"));
        assertEquals(GuardianRequest.Action.SETUP, of("betta://guardian/setup/"));
    }

    @Test public void notGuardianOrUnknown() {
        assertEquals(GuardianRequest.Action.UNKNOWN, of("systemux://library"));
        assertEquals(GuardianRequest.Action.UNKNOWN, of("systemux://dialog/guardian-adjust"));
        assertEquals(GuardianRequest.Action.UNKNOWN, of("systemux://guardian/teleport"));
        assertEquals(GuardianRequest.Action.UNKNOWN, of("systemux://guardian/drawcouch"));   // case kept
        assertEquals(GuardianRequest.Action.UNKNOWN, GuardianRequest.of(null));
    }

    @Test public void modes() {
        assertEquals(0, of("systemux://guardian/roomscale-setup").setupMode);
        assertEquals(1, of("systemux://guardian/stationary-setup").setupMode);
        assertEquals(4, of("systemux://guardian/adjust-setup").setupMode);
        assertTrue(GuardianRequest.startsSetup(GuardianRequest.Action.ADJUST_FLOOR));
        assertFalse(GuardianRequest.startsSetup(GuardianRequest.Action.UPDATE_STATE));
    }

    @Test public void whatLineageCanDo() {
        assertTrue(GuardianRequest.lineageNow(GuardianRequest.Action.ROOMSCALE_SETUP));
        assertFalse(GuardianRequest.lineageNow(GuardianRequest.Action.STATIONARY_SETUP));
        assertFalse(GuardianRequest.lineageNow(GuardianRequest.Action.PASSTHROUGH_ON_DEMAND));
        assertFalse(GuardianRequest.Action.ROOM_CAPTURE.onQuest1);
        assertEquals("boundary_clear", GuardianRequest.playspaceLine(GuardianRequest.Action.CLEAR_HISTORY));
        assertNull(GuardianRequest.playspaceLine(GuardianRequest.Action.SETUP));
    }

    @Test public void activation() {
        assertFalse(GuardianRequest.requestsActivation(0, false));
        assertFalse(GuardianRequest.requestsActivation(1, false));   // PTOD never asks
        assertTrue(GuardianRequest.requestsActivation(2, false));
        assertTrue(GuardianRequest.requestsActivation(4, false));
        assertFalse(GuardianRequest.requestsActivation(3, true));    // shell already in front
        assertFalse(GuardianRequest.requestsActivation(5, false));
    }
}
