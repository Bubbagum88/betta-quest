package io.github.bubbagum88.questshell.settings;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.bubbagum88.questshell.core.AppCommands;
import io.github.bubbagum88.questshell.core.AppEntry;
import io.github.bubbagum88.questshell.core.Catalog;
import io.github.bubbagum88.questshell.core.Helper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Apps > Permissions: pick a group (Camera, Microphone, ...), then see every
 * app that asks for it with one switch each (stock's permission group section;
 * {@link PermissionGroups}). System packages are not listed: the helper
 * refuses them. Changes go through the root helper, one command per permission.
 */
final class PermissionGroupsSection implements SettingsSection {
    @Override public String title() { return "Permissions"; }

    @Override
    public View createView(Context context) {
        LinearLayout box = Ui.column(context);
        showGroups(context, box);
        return box;
    }

    private static void showGroups(Context context, LinearLayout box) {
        box.removeAllViews();
        for (PermissionGroups.Group group : PermissionGroups.ALL) {
            box.addView(Ui.arrow(context, group.label, "", () -> showApps(context, box, group)));
        }
    }

    private static void showApps(Context context, LinearLayout box, PermissionGroups.Group group) {
        box.removeAllViews();
        box.addView(Ui.arrow(context, "\u2039 " + group.label, "Back to groups", () -> showGroups(context, box)));
        TextView loading = Ui.text(context, "Loading apps...");
        box.addView(loading);
        Context app = context.getApplicationContext();
        new Thread(() -> {
            List<Row> rows = load(app, group);
            box.post(() -> {
                box.removeView(loading);
                if (rows.isEmpty()) {
                    box.addView(Ui.text(context, "No app asks for " + group.label.toLowerCase(Locale.ROOT) + "."));
                }
                for (Row row : rows) {
                    box.addView(Ui.toggle(context, row.label, row.granted, on -> new Thread(() -> {
                        for (String permission : row.permissions) {
                            Helper.request(app, AppCommands.permission(row.pkg, permission, on));
                        }
                    }, "settings-permission-group").start()));
                }
            });
        }, "settings-permission-load").start();
    }

    private static final class Row {
        final String pkg, label;
        final boolean granted;
        final List<String> permissions;
        Row(String pkg, String label, boolean granted, List<String> permissions) {
            this.pkg = pkg; this.label = label; this.granted = granted; this.permissions = permissions;
        }
    }

    private static List<Row> load(Context context, PermissionGroups.Group group) {
        PackageManager pm = context.getPackageManager();
        List<Row> rows = new ArrayList<>();
        for (AppEntry entry : Catalog.load(context)) {
            if (AppCommands.check(entry.packageName) != null) continue;
            PackageInfo info;
            try {
                info = pm.getPackageInfo(entry.packageName, PackageManager.GET_PERMISSIONS);
            } catch (PackageManager.NameNotFoundException e) {
                continue;
            }
            List<String> asked = PermissionGroups.requestedIn(group, info.requestedPermissions);
            if (asked.isEmpty()) continue;
            rows.add(new Row(entry.packageName, entry.label,
                    PermissionGroups.granted(group, info.requestedPermissions, info.requestedPermissionsFlags,
                            PackageInfo.REQUESTED_PERMISSION_GRANTED), asked));
        }
        Collections.sort(rows, (a, b) -> a.label.compareToIgnoreCase(b.label));
        return rows;
    }
}
