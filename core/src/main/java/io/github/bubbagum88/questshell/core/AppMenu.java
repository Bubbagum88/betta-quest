package io.github.bubbagum88.questshell.core;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Menu;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import android.view.View;
import android.widget.EditText;
import android.widget.PopupMenu;
import android.widget.Toast;

/**
 * The long-press menu every feature shows for an app.
 */
public final class AppMenu {
    private AppMenu() {}

    /** One action in the menu; {@code refresh} says the screen should redraw after it. */
    private static final class Entry {
        final String label;
        final boolean refresh;
        final Runnable run;
        Entry(String label, boolean refresh, Runnable run) {
            this.label = label;
            this.refresh = refresh;
            this.run = run;
        }
    }

    private static List<Entry> entries(ShellHost host, AppEntry app) {
        Context context = host.context();
        Pins pins = host.pins();
        boolean pinned = pins.contains(app.packageName);
        List<Entry> out = new ArrayList<>();
        out.add(new Entry(pinned ? "Unpin" : "Pin", true, () -> {
            if (pinned) pins.remove(app.packageName);
            else pins.add(app.packageName);
        }));
        if (pinned) {
            out.add(new Entry("Move left", true, () -> pins.move(app.packageName, -1)));
            out.add(new Entry("Move right", true, () -> pins.move(app.packageName, 1)));
        }
        if (host.recents().contains(app.packageName)) {
            out.add(new Entry("Remove from recents", true, () -> host.recents().remove(app.packageName)));
        }
        out.add(new Entry("Rename", false, () -> showRename(host, app)));
        out.add(new Entry(app.hidden ? "Unhide" : "Hide", true, () -> {
            app.hidden = !app.hidden;
            host.custom().setHidden(app.packageName, app.hidden);
            if (app.hidden) {
                Toast.makeText(context, app.label + " is hidden. The Library's Hidden filter shows it.", Toast.LENGTH_LONG).show();
            }
        }));
        AppLock lock = new AppLock(context);
        boolean locked = lock.isLocked(app.packageName);
        if (lock.available()) out.add(new Entry(locked ? "Unlock" : "Lock", false, () -> lock.setLocked(app, !locked)));
        out.add(new Entry("App info", false, () -> openAppInfo(context, app)));
        if (!app.system) out.add(new Entry("Uninstall", false, () -> openUninstall(context, app)));
        return out;
    }

    public static void show(ShellHost host, View anchor, AppEntry app) {
        Context context = host.context();
        List<Entry> entries = entries(host, app);
        if (NavigatorLayout.ID.equals(Layouts.current(context).id())) {
            showCard(host, anchor, app, entries);
            return;
        }
        PopupMenu popup = new PopupMenu(context, anchor);
        Menu menu = popup.getMenu();
        for (int i = 0; i < entries.size(); i++) menu.add(Menu.NONE, i, Menu.NONE, entries.get(i).label);
        popup.setOnMenuItemClickListener(item -> {
            Entry e = entries.get(item.getItemId());
            e.run.run();
            if (e.refresh) host.refresh();
            return true;
        });
        popup.show();
    }

    /**
     * Navigator's context card (Q3): a small themed card beside the tile with
     * the app's name and a close mark on top, then the actions as plain rows.
     * One flat rounded fill, no shadow.
     */
    private static void showCard(ShellHost host, View anchor, AppEntry app, List<Entry> entries) {
        Context context = host.context();
        Theme theme = Themes.current(context);
        float dp = context.getResources().getDisplayMetrics().density;
        int pad = Math.round(12 * dp);
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(theme.surfaceRaised);
        bg.setCornerRadius(theme.radiusTile * dp);
        card.setBackground(bg);
        card.setPadding(pad, pad, pad, pad);
        PopupWindow window = new PopupWindow(card, Math.round(240 * dp),
                ViewGroup.LayoutParams.WRAP_CONTENT, true);

        LinearLayout head = new LinearLayout(context);
        head.setOrientation(LinearLayout.HORIZONTAL);
        TextView name = new TextView(context);
        name.setText(app.label);
        name.setTextColor(theme.text);
        name.setTextSize(theme.bodySp);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        head.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = new TextView(context);
        close.setText("\u00D7");
        close.setTextColor(theme.textMuted);
        close.setTextSize(theme.bodySp);
        close.setPadding(pad, 0, 0, 0);
        close.setContentDescription("Close");
        close.setOnClickListener(v -> window.dismiss());
        head.addView(close);
        card.addView(head);

        for (Entry e : entries) {
            TextView row = new TextView(context);
            row.setText(e.label);
            row.setTextColor(theme.text);
            row.setTextSize(theme.bodySp);
            row.setPadding(0, pad, 0, pad / 2);
            row.setOnClickListener(v -> {
                window.dismiss();
                e.run.run();
                if (e.refresh) host.refresh();
            });
            card.addView(row);
        }
        window.setOutsideTouchable(true);
        window.showAsDropDown(anchor, anchor.getWidth(), -anchor.getHeight());
    }

    /**
     * Asks for a new name; an empty name or "Own name" goes back to the app's own.
     */
    private static void showRename(ShellHost host, AppEntry app) {
        Context context = host.context();
        EditText input = new EditText(context);
        input.setSingleLine(true);
        input.setText(app.label);
        input.setSelection(app.label.length());
        input.setHint(app.realLabel);
        Dialogs.show(context, new AlertDialog.Builder(context).setTitle("Rename " + app.realLabel).setView(input).setPositiveButton("Save", (d, w) -> rename(host, app, input.getText().toString())).setNeutralButton("Own name", (d, w) -> rename(host, app, null)).setNegativeButton("Cancel", null).show());
    }

    private static void rename(ShellHost host, AppEntry app, String name) {
        host.custom().rename(app.packageName, name);
        host.custom().apply(app);
        host.refresh();
    }

    public static void openAppInfo(Context context, AppEntry app) {
        open(context, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", app.packageName, null)));
    }

    public static void openUninstall(Context context, AppEntry app) {
        open(context, new Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.packageName, null)));
    }

    private static void open(Context context, Intent intent) {
        try {
            context.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(context, "Not available on this device: " + intent.getAction(), Toast.LENGTH_LONG).show();
        }
    }
}
