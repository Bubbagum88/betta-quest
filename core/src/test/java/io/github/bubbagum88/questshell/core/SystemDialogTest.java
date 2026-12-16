package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SystemDialogTest {

    @Test public void exitIsModalAndDoesNotGateALaunch() {
        SystemDialog d = SystemDialog.of(SystemDialog.Type.EXIT);
        assertTrue(d.modal());
        assertFalse(d.gatesLaunch());
    }

    @Test public void controllerRequiredGatesALaunchAndIsModal() {
        SystemDialog.Type t = SystemDialog.Type.CONTROLLER_REQUIRED;
        assertTrue(t.modal());
        assertTrue(t.gatesLaunch());
    }

    @Test public void linkAndKeyboardNoticesAreNonModal() {
        assertFalse(SystemDialog.Type.LINK_AVAILABLE.modal());
        assertFalse(SystemDialog.Type.LINK_DISCONNECTED.modal());
        assertFalse(SystemDialog.Type.KEYBOARD_CONNECTED.modal());
    }

    @Test public void knownDialogNamesMapToTheirTypes() {
        assertEquals(SystemDialog.Type.EXIT, SystemDialog.Type.fromName("exit"));
        assertEquals(SystemDialog.Type.CONTROLLER_REQUIRED,
                SystemDialog.Type.fromName("app_launch_blocked_controller_required"));
        assertEquals(SystemDialog.Type.APP_INCOMPATIBLE,
                SystemDialog.Type.fromName("app_mode_incompat"));
        assertEquals(SystemDialog.Type.LOW_STORAGE,
                SystemDialog.Type.fromName("app-download-failure-low-storage"));
        assertEquals(SystemDialog.Type.LINK_AVAILABLE,
                SystemDialog.Type.fromName("oculus_link_available"));
        assertEquals(SystemDialog.Type.KEYBOARD_CONNECTED,
                SystemDialog.Type.fromName("physical-tracked-keyboard-connected"));
    }

    @Test public void droppedAndUnknownNamesFallToGeneric() {
        // Meta's managed-device / social / abuse dialogs are dropped by Betta.
        assertEquals(SystemDialog.Type.GENERIC, SystemDialog.Type.fromName("mvan-sideloading-restricted"));
        assertEquals(SystemDialog.Type.GENERIC, SystemDialog.Type.fromName("abuse_report_error"));
        assertEquals(SystemDialog.Type.GENERIC, SystemDialog.Type.fromName("something_new"));
        assertEquals(SystemDialog.Type.GENERIC, SystemDialog.Type.fromName(null));
    }

    @Test public void forRouteReadsADialogRoute() {
        SystemDialog d = SystemDialog.forRoute(Route.parse("systemux://dialog/exit"));
        assertEquals(SystemDialog.Type.EXIT, d.type());
    }

    @Test public void forRouteOnANonDialogRouteIsGeneric() {
        SystemDialog d = SystemDialog.forRoute(Route.parse("systemux://library"));
        assertEquals(SystemDialog.Type.GENERIC, d.type());
    }

    @Test public void aGatingDialogCanHoldAPendingLaunch() {
        Route launch = Route.parse("vrdesktop://com.example.app/.Main");
        SystemDialog d = SystemDialog.of(SystemDialog.Type.CONTROLLER_REQUIRED)
                .withPendingLaunch(launch);
        assertTrue(d.hasPendingLaunch());
        assertSame(launch, d.pendingLaunch());
    }

    @Test public void aNonGatingDialogIgnoresAPendingLaunch() {
        Route launch = Route.parse("vrdesktop://com.example.app/.Main");
        SystemDialog d = SystemDialog.of(SystemDialog.Type.EXIT).withPendingLaunch(launch);
        assertFalse(d.hasPendingLaunch());
        assertNull(d.pendingLaunch());
    }

    @Test public void aFreshDialogHasNoPendingLaunch() {
        assertFalse(SystemDialog.of(SystemDialog.Type.CONTROLLER_REQUIRED).hasPendingLaunch());
    }

    @Test public void routeNameBecomesCommonIdWithUnderscores() {
        SystemDialog d = SystemDialog.forRoute(Route.parse("systemux://dialog/app-download-failure-low-storage"));
        org.junit.Assert.assertEquals("app-download-failure-low-storage", d.name());
        org.junit.Assert.assertEquals("common_system_dialog_app_download_failure_low_storage", d.commonId());
        org.junit.Assert.assertEquals(SystemDialog.Type.LOW_STORAGE, d.type());
    }

    @Test public void nameSurvivesPendingLaunchAndTypeOnlyHasNone() {
        SystemDialog d = SystemDialog.forRoute(Route.parse("systemux://dialog/app_launch_blocked_controller_required"))
                .withPendingLaunch(Route.parse("systemux://library"));
        org.junit.Assert.assertEquals("common_system_dialog_app_launch_blocked_controller_required", d.commonId());
        org.junit.Assert.assertNull(SystemDialog.of(SystemDialog.Type.EXIT).commonId());
    }
}
