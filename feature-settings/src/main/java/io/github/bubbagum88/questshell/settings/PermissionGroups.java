package io.github.bubbagum88.questshell.settings;

import java.util.ArrayList;
import java.util.List;

/**
 * Settings > Apps > Permissions rules: the permission groups Betta can switch
 * and which of an app's requested permissions fall in a group. Stock lists
 * the apps that ask for a group's dangerous permissions, A to Z, with one
 * switch per app that grants or revokes all of that app's permissions in the
 * group (port map settings-classes.md, permission group rows). The permission
 * names are the ones the root helper allows ({@code AppCommands.PERMISSIONS}).
 */
final class PermissionGroups {
    private PermissionGroups() {}

    /** A group: what the user reads and the permissions it holds. */
    static final class Group {
        final String label;
        final String[] permissions;
        Group(String label, String... permissions) { this.label = label; this.permissions = permissions; }
    }

    static final Group[] ALL = {
        new Group("Camera", "android.permission.CAMERA"),
        new Group("Microphone", "android.permission.RECORD_AUDIO"),
        new Group("Location", "android.permission.ACCESS_FINE_LOCATION", "android.permission.ACCESS_COARSE_LOCATION"),
        new Group("Files", "android.permission.READ_EXTERNAL_STORAGE", "android.permission.WRITE_EXTERNAL_STORAGE"),
        new Group("Contacts", "android.permission.READ_CONTACTS"),
        new Group("Phone", "android.permission.READ_PHONE_STATE"),
        new Group("Body sensors", "android.permission.BODY_SENSORS"),
    };

    /** The group's permissions that {@code requested} contains, in the group's order. */
    static List<String> requestedIn(Group group, String[] requested) {
        List<String> out = new ArrayList<>();
        if (requested == null) return out;
        for (String permission : group.permissions) {
            for (String r : requested) {
                if (permission.equals(r)) { out.add(permission); break; }
            }
        }
        return out;
    }

    /**
     * True when every permission of the group the app requests is granted,
     * and it requests at least one. {@code flags} is parallel to
     * {@code requested} (PackageInfo's requestedPermissionsFlags);
     * {@code grantedBit} is REQUESTED_PERMISSION_GRANTED.
     */
    static boolean granted(Group group, String[] requested, int[] flags, int grantedBit) {
        if (requested == null || flags == null) return false;
        boolean any = false;
        for (String permission : group.permissions) {
            for (int i = 0; i < requested.length && i < flags.length; i++) {
                if (!permission.equals(requested[i])) continue;
                any = true;
                if ((flags[i] & grantedBit) == 0) return false;
            }
        }
        return any;
    }
}
