package io.github.bubbagum88.questshell.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import io.github.bubbagum88.questshell.core.AppCommands;

import java.util.Arrays;

import org.junit.Test;

public class PermissionGroupsTest {
    private static final PermissionGroups.Group LOCATION = PermissionGroups.ALL[2];
    private static final int GRANTED = 2;

    @Test
    public void everyGroupPermissionIsOneTheHelperAllows() {
        for (PermissionGroups.Group g : PermissionGroups.ALL) {
            for (String p : g.permissions) assertTrue(p, AppCommands.permissionAllowed(p));
        }
    }

    @Test
    public void findsOnlyTheGroupsPermissionsInGroupOrder() {
        String[] asked = {"android.permission.CAMERA", "android.permission.ACCESS_COARSE_LOCATION",
                "android.permission.ACCESS_FINE_LOCATION"};
        assertEquals(Arrays.asList("android.permission.ACCESS_FINE_LOCATION",
                "android.permission.ACCESS_COARSE_LOCATION"), PermissionGroups.requestedIn(LOCATION, asked));
        assertTrue(PermissionGroups.requestedIn(LOCATION, null).isEmpty());
    }

    @Test
    public void grantedNeedsEveryRequestedPermissionGranted() {
        String[] asked = {"android.permission.ACCESS_FINE_LOCATION", "android.permission.ACCESS_COARSE_LOCATION"};
        assertTrue(PermissionGroups.granted(LOCATION, asked, new int[] {GRANTED, GRANTED}, GRANTED));
        assertFalse(PermissionGroups.granted(LOCATION, asked, new int[] {GRANTED, 0}, GRANTED));
        assertFalse(PermissionGroups.granted(LOCATION, new String[] {"android.permission.CAMERA"}, new int[] {GRANTED}, GRANTED));
        assertFalse(PermissionGroups.granted(LOCATION, null, null, GRANTED));
    }
}
