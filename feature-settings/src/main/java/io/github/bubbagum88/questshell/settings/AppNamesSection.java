package io.github.bubbagum88.questshell.settings;

import android.content.Context;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import io.github.bubbagum88.questshell.core.AppCustom;
import io.github.bubbagum88.questshell.core.AppEntry;
import io.github.bubbagum88.questshell.core.Catalog;
import io.github.bubbagum88.questshell.core.ShellHost;

import java.util.List;

/**
 * Apps › Hide and rename: every launchable app with a Hidden switch and a
 * name box. Moved here from the app grid's long-press menu, so Settings owns
 * the shell's customization. Stored in Betta's own preferences
 * ({@link AppCustom}); nothing about the apps themselves changes.
 */
final class AppNamesSection implements SettingsSection {
    @Override public String title() { return "Hide and rename apps"; }

    @Override
    public View createView(Context context) {
        return createView(context, null);
    }

    @Override
    public View createView(Context context, ShellHost host) {
        LinearLayout box = Ui.column(context);
        TextView status = Ui.text(context, "Loading apps...");
        box.addView(status);
        Context app = context.getApplicationContext();
        new Thread(() -> {
            List<AppEntry> apps = Catalog.load(app);
            box.post(() -> {
                box.removeView(status);
                AppCustom custom = new AppCustom(app);
                for (AppEntry entry : apps) box.addView(row(context, custom, entry, host));
                if (apps.isEmpty()) box.addView(Ui.text(context, "No apps found."));
            });
        }, "settings-apps").start();
        return box;
    }

    private static View row(Context context, AppCustom custom, AppEntry entry, ShellHost host) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        EditText name = new EditText(context);
        name.setSingleLine(true);
        name.setHint(entry.realLabel);
        String own = custom.name(entry.packageName);
        name.setText(own == null ? "" : own);
        row.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Button save = new Button(context);
        Ui.styleButton(save, false);
        save.setText("Rename");
        save.setAllCaps(false);
        save.setOnClickListener(v -> {
            custom.rename(entry.packageName, name.getText().toString());
            if (host != null) host.refresh();
        });
        row.addView(save);
        Switch hidden = Ui.toggle(context, "Hidden", custom.isHidden(entry.packageName), on -> {
            custom.setHidden(entry.packageName, on);
            if (host != null) host.refresh();
        });
        row.addView(hidden);
        return row;
    }
}
