package io.github.bubbagum88.questshell.settings;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.text.format.Formatter;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;

import io.github.bubbagum88.questshell.core.AppCommands;
import io.github.bubbagum88.questshell.core.AppDetails;
import io.github.bubbagum88.questshell.core.AppEntry;
import io.github.bubbagum88.questshell.core.Catalog;
import io.github.bubbagum88.questshell.core.Helper;
import io.github.bubbagum88.questshell.core.ShellHost;

import java.util.List;

/**
 * Apps > Manage apps: every launchable app, and for one app its version and
 * size, a Force stop, Clear data and Uninstall (each asks first, in place:
 * Settings opens in a panel, where dialogs can't be seen) and a switch for
 * each runtime permission it asks for. Stop, clear, uninstall and
 * permissions go through Betta's root helper, which refuses system packages
 * and Betta itself. Open goes through the host, so Home opens the app in a
 * window.
 */
final class AppsSection implements SettingsSection {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    @Override public String title() { return "Manage apps"; }

    @Override
    public View createView(Context context) {
        return createView(context, null);
    }

    @Override
    public View createView(Context context, ShellHost host) {
        LinearLayout box = Ui.column(context);
        showList(context, host, box);
        return box;
    }

    private static void showList(Context context, ShellHost host, LinearLayout box) {
        box.removeAllViews();
        box.addView(Ui.text(context, "Loading apps..."));
        Context app = context.getApplicationContext();
        new Thread(() -> {
            List<AppEntry> apps = Catalog.load(app);
            MAIN.post(() -> {
                box.removeAllViews();
                if (apps.isEmpty()) box.addView(Ui.text(context, "No apps found."));
                for (AppEntry entry : apps) {
                    Button b = new Button(context);
                    Ui.styleButton(b, false);
                    b.setAllCaps(false);
                    b.setText(entry.label + (entry.system ? "  (system)" : ""));
                    b.setOnClickListener(v -> showApp(context, host, box, entry));
                    box.addView(b);
                }
            });
        }, "settings-manage-apps").start();
    }

    private static void showApp(Context context, ShellHost host, LinearLayout box, AppEntry app) {
        box.removeAllViews();
        box.addView(button(context, "‹ All apps", v -> showList(context, host, box)));
        box.addView(Ui.text(context, app.label));
        box.addView(Ui.text(context, app.packageName + "\nVersion " + app.versionName + " (" + app.versionCode + ")"));
        android.widget.TextView size = Ui.text(context, "Size: counting...");
        box.addView(size);
        new Thread(() -> {
            long bytes = AppDetails.totalBytes(context, app.packageName);
            String text = bytes >= 0 ? "Size: " + Formatter.formatShortFileSize(context, bytes) + " (app, data and cache)"
                    : "Size: " + Formatter.formatShortFileSize(context, app.apkBytes) + " (the app only; more needs usage access)";
            MAIN.post(() -> size.setText(text));
        }, "settings-app-size").start();

        if (app.launchIntent != null) {
            box.addView(button(context, "Open", v -> {
                if (host != null) host.launch(app);
                else context.startActivity(app.launchIntent);
            }));
        }
        LinearLayout actions = Ui.column(context);
        box.addView(actions);
        if (AppCommands.check(app.packageName) != null) {
            actions.addView(Ui.text(context, "A system app: Betta doesn't stop, clear or remove these from here."));
        } else {
            actions.addView(action(context, host, box, app, "Force stop", AppCommands.stop(app.packageName),
                    "Stops " + app.label + " now."));
            actions.addView(action(context, host, box, app, "Clear data", AppCommands.clear(app.packageName),
                    "Deletes all of " + app.label + "'s data, including saves, and its permissions. This can't be undone."));
            if (!app.system) {
                actions.addView(action(context, host, box, app, "Uninstall", AppCommands.uninstall(app.packageName),
                        "Removes " + app.label + " and its data."));
            }
            showPermissions(context, box, app);
        }
    }

    /** A button that asks in place, then sends {@code command}. */
    private static View action(Context context, ShellHost host, LinearLayout box, AppEntry app, String label,
                               String command, String warning) {
        LinearLayout row = Ui.column(context);
        row.addView(button(context, label, v -> {
            row.removeAllViews();
            row.addView(Ui.text(context, warning));
            row.addView(button(context, label + " " + app.label + "?", w -> {
                row.removeAllViews();
                row.addView(Ui.text(context, "Working..."));
                new Thread(() -> {
                    String answer = Helper.request(context, command);
                    MAIN.post(() -> {
                        row.removeAllViews();
                        row.addView(Ui.text(context, label + ": " + (answer == null
                                ? "Betta's root helper didn't answer."
                                : answer.startsWith("ok") ? "done." : "the helper said: " + answer)));
                    });
                }, "settings-app-action").start();
            }));
            row.addView(button(context, "Cancel", w -> showApp(context, host, box, app)));
        }));
        return row;
    }

    /** One switch per permission from the list that the app asks for. Read in Betta; set through the helper. */
    private static void showPermissions(Context context, LinearLayout box, AppEntry app) {
        PackageManager pm = context.getPackageManager();
        PackageInfo info;
        try {
            info = pm.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS);
        } catch (PackageManager.NameNotFoundException e) {
            return;
        }
        if (info.requestedPermissions == null) return;
        LinearLayout list = Ui.column(context);
        boolean any = false;
        for (String[] row : AppCommands.PERMISSIONS) {
            for (int i = 0; i < info.requestedPermissions.length; i++) {
                if (!row[1].equals(info.requestedPermissions[i])) continue;
                boolean granted = (info.requestedPermissionsFlags[i] & PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0;
                String permission = row[1];
                android.widget.Switch sw = Ui.toggle(context, row[0], granted, on -> new Thread(() ->
                        Helper.request(context, AppCommands.permission(app.packageName, permission, on)),
                        "settings-app-permission").start());
                list.addView(sw);
                any = true;
            }
        }
        box.addView(Ui.text(context, any ? "\nPermissions" : "\nThis app asks for none of the permissions Betta can change."));
        if (any) box.addView(list);
    }

    private static Button button(Context context, String label, View.OnClickListener click) {
        Button b = new Button(context);
        Ui.styleButton(b, false);
        b.setAllCaps(false);
        b.setText(label);
        b.setOnClickListener(click);
        return b;
    }
}
