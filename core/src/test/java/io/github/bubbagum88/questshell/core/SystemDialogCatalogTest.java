package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SystemDialogCatalogTest {

    @Test public void keptDialogsAreKept() {
        assertFalse(SystemDialogCatalog.isDropped("app_launch_blocked_controller_required"));
        assertFalse(SystemDialogCatalog.isDropped("app_launch_blocked_hands_required"));
        assertFalse(SystemDialogCatalog.isDropped("app_download_failure_low_storage"));
        assertFalse(SystemDialogCatalog.isDropped("file_picker"));
        assertFalse(SystemDialogCatalog.isDropped("re_auth"));
        assertFalse(SystemDialogCatalog.isDropped("set_remove_lock_mechanism"));
        assertFalse(SystemDialogCatalog.isDropped("local_stream_start"));
        assertFalse(SystemDialogCatalog.isDropped("oculus_link_available"));
    }

    @Test public void accountAndCloudDialogsAreDropped() {
        assertTrue(SystemDialogCatalog.isDropped("mvan_launch_restricted"));
        assertTrue(SystemDialogCatalog.isDropped("app_launch_blocked_mvan_restricted"));
        assertTrue(SystemDialogCatalog.isDropped("app_launch_blocked_cloud_storage"));
        assertTrue(SystemDialogCatalog.isDropped("integrity_launch_restricted"));
        assertTrue(SystemDialogCatalog.isDropped("abuse_report_error_unavailable"));
        assertTrue(SystemDialogCatalog.isDropped("facebook_block"));
        assertTrue(SystemDialogCatalog.isDropped("messenger_integrity"));
        assertTrue(SystemDialogCatalog.isDropped("livestream_setting"));
        assertTrue(SystemDialogCatalog.isDropped("enterprise_cast_to_browser_pin"));
    }

    @Test public void quest2TrackedKeyboardDialogsAreDropped() {
        assertTrue(SystemDialogCatalog.isDropped("physical_tracked_keyboard_connected"));
        assertTrue(SystemDialogCatalog.isDropped("physical_tracked_keyboard_debug_vidpid"));
        assertTrue(SystemDialogCatalog.isDropped("set_local_physical_tracked_keyboard"));
        assertTrue(SystemDialogCatalog.isDropped("set_remote_physical_tracked_keyboard"));
    }

    @Test public void theCommonPrefixIsAccepted() {
        assertTrue(SystemDialogCatalog.isDropped("common_system_dialog_facebook_block"));
        assertFalse(SystemDialogCatalog.isDropped("common_system_dialog_file_picker"));
        assertEquals(SystemDialogCatalog.Disposition.DROP,
                SystemDialogCatalog.of("common_system_dialog_mvan_sideloading_restricted"));
        assertEquals(SystemDialogCatalog.Disposition.KEEP,
                SystemDialogCatalog.of("common_system_dialog_re_auth"));
    }

    @Test public void unknownOrNullIsKept() {
        assertEquals(SystemDialogCatalog.Disposition.KEEP, SystemDialogCatalog.of("something_new"));
        assertEquals(SystemDialogCatalog.Disposition.KEEP, SystemDialogCatalog.of(null));
    }

    @Test public void guardianSetupDialogsAreAlwaysKept() {
        assertTrue(SystemDialogCatalog.isGuardianDialog("GUARDIAN_BOUNDARY_CONFIRM"));
        assertFalse(SystemDialogCatalog.isDropped("GUARDIAN_BOUNDARY_CONFIRM"));
        assertFalse(SystemDialogCatalog.isDropped("GUARDIAN_BOUNDARY_COMPLETE"));
        assertFalse(SystemDialogCatalog.isDropped("GUARDIAN_CONFIRM_FLOOR"));
        assertFalse(SystemDialogCatalog.isGuardianDialog("shell_dialog_guardian_adjust"));
        assertFalse(SystemDialogCatalog.isGuardianDialog(null));
    }

    @Test public void droppedActionIsCancel() {
        assertEquals("cancel", SystemDialogCatalog.DROPPED_ACTION);
    }
}
