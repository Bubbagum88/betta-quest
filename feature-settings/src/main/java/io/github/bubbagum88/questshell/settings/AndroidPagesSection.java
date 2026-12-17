package io.github.bubbagum88.questshell.settings;

import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.Button;

import io.github.bubbagum88.questshell.core.ShellHost;
import android.widget.LinearLayout;
import android.widget.Toast;

/**
 * Android's real settings pages, by explicit component (spec 05). An explicit
 * component skips VrShell's relay of android.settings actions to Meta's pages.
 */
final class AndroidPagesSection implements SettingsSection {
    private static final String SETTINGS = "com.android.settings";
    private static final String[][] PAGES = {
            {"Developer options", "com.android.settings.Settings$DevelopmentSettingsDashboardActivity"},
            {"Apps", "com.android.settings.Settings$ManageApplicationsActivity"},
            {"Date & time", "com.android.settings.Settings$DateTimeSettingsActivity"},
            // Standard actions (Android resolves them): per-app notifications and default apps.
            {"App notifications", "android.settings.ALL_APPS_NOTIFICATION_SETTINGS"},
            {"Default apps", "android.settings.MANAGE_DEFAULT_APPS_SETTINGS"},
            {"Screen lock and security", "android.settings.SECURITY_SETTINGS"},
            {"Accessibility services", "android.settings.ACCESSIBILITY_SETTINGS"},
            {"Text-to-speech", "android.settings.TTS_SETTINGS"},
            {"Keyboards", "android.settings.INPUT_METHOD_SETTINGS"},
    };

    @Override public String title() { return "Android settings"; }

    @Override
    public View createView(Context context) {
        return createView(context, null);
    }

    /** With a host, the page opens through it: in a window inside Home, never a flat screen. */
    @Override
    public View createView(Context context, ShellHost host) {
        LinearLayout box = Ui.column(context);
        box.addView(Ui.text(context, "Android's own pages, not Meta's."));
        for (String[] page : PAGES) {
            Button button = new Button(context);
            Ui.styleButton(button, false);
            button.setText(page[0]);
            button.setAllCaps(false);
            button.setOnClickListener(v -> open(context, host, page[0], page[1]));
            box.addView(button);
        }
        return box;
    }

    private static void open(Context context, ShellHost host, String name, String activity) {
        Intent intent = (activity.contains("$")
                ? new Intent(Intent.ACTION_MAIN).setComponent(new ComponentName(SETTINGS, activity))
                : new Intent(activity))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (host != null) {
            host.startSystemActivity(intent);
            return;
        }
        try {
            context.startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(context, "Couldn't open " + name + " here", Toast.LENGTH_LONG).show();
        }
    }
}
