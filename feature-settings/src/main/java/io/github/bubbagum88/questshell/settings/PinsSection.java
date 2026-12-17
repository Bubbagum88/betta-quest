package io.github.bubbagum88.questshell.settings;

import android.content.Context;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.bubbagum88.questshell.core.AppEntry;
import io.github.bubbagum88.questshell.core.Catalog;
import io.github.bubbagum88.questshell.core.Pins;
import io.github.bubbagum88.questshell.core.ShellHost;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Customization › Pinned apps: the dock's pins in order, each with up, down
 * and unpin, and every other app with Pin. Moved here from the app grid's
 * long-press menu; the order is {@link Pins}' own.
 */
final class PinsSection implements SettingsSection {
    @Override public String title() { return "Pinned apps"; }

    @Override
    public View createView(Context context) {
        return createView(context, null);
    }

    @Override
    public View createView(Context context, ShellHost host) {
        LinearLayout box = Ui.column(context);
        box.addView(Ui.text(context, "Loading apps..."));
        Context app = context.getApplicationContext();
        new Thread(() -> {
            List<AppEntry> apps = Catalog.load(app);
            box.post(() -> fill(context, box, new Pins(app), apps, host));
        }, "settings-pins").start();
        return box;
    }

    private static void fill(Context context, LinearLayout box, Pins pins, List<AppEntry> apps, ShellHost host) {
        box.removeAllViews();
        Map<String, String> labels = new HashMap<>();
        for (AppEntry entry : apps) labels.put(entry.packageName, entry.label);
        Runnable changed = () -> {
            if (host != null) host.refresh();
            fill(context, box, pins, apps, host);
        };
        List<String> pinned = pins.list();
        box.addView(Ui.text(context, pinned.isEmpty() ? "Nothing pinned." : "Pinned, in dock order:"));
        for (int i = 0; i < pinned.size(); i++) {
            String pkg = pinned.get(i);
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            String label = labels.containsKey(pkg) ? labels.get(pkg) : pkg;
            row.addView(Ui.text(context, label), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            if (i > 0) row.addView(button(context, "Up", () -> { pins.move(pkg, -1); changed.run(); }));
            if (i < pinned.size() - 1) row.addView(button(context, "Down", () -> { pins.move(pkg, 1); changed.run(); }));
            row.addView(button(context, "Unpin", () -> { pins.remove(pkg); changed.run(); }));
            box.addView(row);
        }
        TextView others = Ui.text(context, "Other apps:");
        box.addView(others);
        for (AppEntry entry : apps) {
            if (pins.contains(entry.packageName)) continue;
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.addView(Ui.text(context, entry.label), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(button(context, "Pin", () -> { pins.add(entry.packageName); changed.run(); }));
            box.addView(row);
        }
    }

    private static Button button(Context context, String label, Runnable click) {
        Button button = new Button(context);
        Ui.styleButton(button, false);
        button.setText(label);
        button.setAllCaps(false);
        button.setOnClickListener(v -> click.run());
        return button;
    }
}
