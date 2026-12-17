package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.*;

import org.junit.Test;

public class GuardianSettingsTrackingTest {
    @Test public void paramsClampAndRefuse() {
        GuardianSettings s = new GuardianSettings();
        assertEquals(0, s.setParam(GuardianSettings.HMD_TRIGGER_DIST, 3f, false));
        assertEquals(1.0f, s.hmdTriggerDistance, 0f);
        assertEquals(0, s.setParam(GuardianSettings.TRACKING_MODE, 2f, false));
        assertTrue(s.threeDof && s.threeDofForced);
        assertEquals(0, s.setParam(GuardianSettings.TRACKING_MODE, 0f, false));
        assertFalse(s.threeDof || s.threeDofForced);
        assertEquals(-1, s.setParam(23, 1f, false));
        assertEquals(-1, s.setParam(GuardianSettings.SETTINGS_CONFIG, 1f, false));
        assertEquals(-1, s.setParam(GuardianSettings.HMD_TRIGGER_DIST, 0.3f, true));
        assertEquals(1.0f, s.hmdTriggerDistance, 0f);
        s.setParam(GuardianSettings.PASSTHROUGH_PERCENT, 100f, false);
        assertEquals(100, s.passthroughPercent);
    }

    @Test public void jsonRoundTripAndVersionCheck() {
        GuardianSettings s = new GuardianSettings();
        s.hmdTriggerDistance = 0.75f;
        s.glanceable = true;
        s.boundaryColor = 3;
        GuardianSettings r = GuardianSettings.fromJson(s.toJson());
        assertEquals(0.75f, r.hmdTriggerDistance, 1e-4f);
        assertTrue(r.glanceable);
        assertEquals(3, r.boundaryColor);
        assertFalse(r.paused);
        GuardianSettings old = GuardianSettings.fromJson("{\"settings\":{\"version\":5,\"hmdTriggerDistance\":0.9}}");
        assertEquals(0.5f, old.hmdTriggerDistance, 0f);
        GuardianSettings clamp = GuardianSettings.fromJson(
                "{\"settings\":{\"version\":6,\"hmdTriggerDistance\":4,\"realityTunerValue\":999,\"guardian_paused\":\"true\"}}");
        assertEquals(1.0f, clamp.hmdTriggerDistance, 0f);
        assertEquals(255, clamp.passthroughPercent);
        assertTrue(clamp.paused);
        assertEquals(0.5f, GuardianSettings.fromJson(null).simpleSetting, 0f);
    }

    @Test public void trackingSettlesThenTracksOrLoses() {
        GuardianTracking t = new GuardianTracking();
        assertEquals(GuardianTracking.SHOW_BLACK, t.display());
        assertEquals(GuardianTracking.State.SETTLING, t.update(true, true, false, false, 0));
        assertEquals(GuardianTracking.State.SETTLING, t.update(true, true, false, false, 1499));
        assertEquals(GuardianTracking.State.TRACKING, t.update(true, true, false, false, 1500));
        assertEquals(GuardianTracking.SHOW_NOTHING, t.display());
        assertEquals(GuardianTracking.State.TRACKING_LOST, t.update(true, false, false, false, 2000));
        assertFalse(t.showLossDialog());
        assertEquals(GuardianTracking.State.PROLONGED_LOSS, t.update(true, false, false, false, 3500));
        assertTrue(t.showLossDialog());
        assertEquals(GuardianTracking.State.PROLONGED_LOSS, t.update(true, false, true, false, 3600));
        assertEquals(GuardianTracking.State.TRACKING, t.update(true, true, false, false, 3700));
    }

    @Test public void relocalizingShowsDotsAndDialogsWin() {
        GuardianTracking t = new GuardianTracking();
        t.update(true, true, false, false, 0);
        t.update(true, true, true, false, 1500);
        assertEquals(GuardianTracking.State.RELOCALIZING, t.state());
        assertEquals(GuardianTracking.SHOW_BLACK_DOTS, t.display());
        assertEquals(GuardianTracking.State.OS_DIALOG, t.update(true, false, true, true, 1600));
        assertEquals(GuardianTracking.SHOW_NOTHING, t.display());
        assertEquals(GuardianTracking.State.SETTLING, t.update(true, true, false, false, 1700));
        assertEquals(GuardianTracking.State.UNMOUNTED, t.update(false, true, false, false, 1800));
    }

    @Test public void lossReasonPriority() {
        assertEquals(19, GuardianTracking.lossDialogId(0x2 | 0x4 | 0x8));
        assertEquals(18, GuardianTracking.lossDialogId(0x4 | 0x8));
        assertEquals(20, GuardianTracking.lossDialogId(0x8));
        assertEquals(17, GuardianTracking.lossDialogId(0x1));
    }

    @Test public void dialogsAndActions() {
        assertEquals("GUARDIAN_CONFIRM_FLOOR", GuardianDialogs.dialogId("CONFIRM_FLOOR"));
        assertEquals("setFloorHeight", GuardianDialogs.buttons("CONFIRM_FLOOR").get(0));
        assertFalse(GuardianDialogs.shows("cancel", false));
        assertTrue(GuardianDialogs.shows("cancel", true));
        assertEquals("startSetup", GuardianDialogs.back("DRAW_BOUNDARY"));
        assertTrue(GuardianDialogs.buttons("TRACKING_LOST").isEmpty());
        assertNull(GuardianDialogs.buttons("NOPE"));
        assertTrue(GuardianDialogs.SETUP_ACTIONS.contains("completeDrawing"));
        assertTrue(GuardianDialogs.needsScrollToEnable("STATIONARY_COMPLETE", "stationaryComplete"));
        assertEquals("BOUNDARY_SETUP_FAILED", GuardianDialogs.afterDrawing(0.9f, 3f));
        assertEquals("SIZE_NOT_OPTIMAL", GuardianDialogs.afterDrawing(1.5f, 3f));
        assertEquals("BOUNDARY_CONFIRM", GuardianDialogs.afterDrawing(2.1f, 2.5f));
    }
}
