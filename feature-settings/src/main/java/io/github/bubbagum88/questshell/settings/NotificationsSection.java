package io.github.bubbagum88.questshell.settings;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;

import io.github.bubbagum88.questshell.core.AppEntry;
import io.github.bubbagum88.questshell.core.Catalog;
import io.github.bubbagum88.questshell.core.NotificationPrefs;

import java.util.List;

/**
 * Sound › Notifications (spec 13, our changes): the toast rules in plain
 * terms. Toasts on or off, the toast sound, and a toast switch per app (an
 * app switched off is still listed in Notifications). Android's own do not
 * disturb also stops toasts.
 */
final class NotificationsSection implements SettingsSection {
    @Override public String title() { return "Notifications"; }

    @Override
    public View createView(Context context) {
        NotificationPrefs prefs = new NotificationPrefs(context);
        LinearLayout box = Ui.column(context);
        box.addView(Ui.toggle(context, "Show toasts", prefs.toasts(), prefs::setToasts));
        box.addView(Ui.toggle(context, "Toast sound", prefs.sound(), prefs::setSound));
        box.addView(Ui.text(context, "Toasts by app (loading apps...)"));
        Context app = context.getApplicationContext();
        new Thread(() -> {
            List<AppEntry> apps = Catalog.load(app);
            box.post(() -> {
                box.removeViewAt(2);
                box.addView(Ui.text(context, "Toasts by app:"));
                for (AppEntry entry : apps) {
                    box.addView(Ui.toggle(context, entry.label, !prefs.muted(entry.packageName),
                            on -> prefs.setMuted(entry.packageName, !on)));
                }
            });
        }, "settings-notifications").start();
        return box;
    }
}
