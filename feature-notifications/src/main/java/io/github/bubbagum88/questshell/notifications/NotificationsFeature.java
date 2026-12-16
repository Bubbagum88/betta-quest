package io.github.bubbagum88.questshell.notifications;

import android.app.AlertDialog;
import android.app.Notification;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.format.DateUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import io.github.bubbagum88.questshell.core.AppEntry;
import io.github.bubbagum88.questshell.core.Dialogs;
import io.github.bubbagum88.questshell.core.Root;
import io.github.bubbagum88.questshell.core.ShellFeature;
import io.github.bubbagum88.questshell.core.ShellHost;

import java.util.List;

/**
 * The notifications panel (spec 13): what is still there, newest first,
 * grouped by app, with an app filter; each can be opened or dismissed, and
 * its own buttons are shown. Compact (Betta's main screen) shows the newest
 * few and a button for the rest.
 */
public final class NotificationsFeature implements ShellFeature {
    private static final int COMPACT_ROWS = 3;
    private final boolean compact;
    private final Handler main = new Handler(Looper.getMainLooper());
    private Context context;
    private LinearLayout header, filters, list;
    private String filter;
    private boolean watching;
    private final Runnable redraw = this::draw;

    /**
     * @param compact the newest few only, for a screen shared with other features
     */
    public NotificationsFeature(boolean compact) {
        this.compact = compact;
    }

    @Override public io.github.bubbagum88.questshell.core.Slot slot() { return io.github.bubbagum88.questshell.core.Slot.NOTIFICATIONS; }
    @Override
    public String title() {
        return "Notifications";
    }

    @Override
    public boolean fillsSpace() {
        return !compact;
    }

    @Override
    public View createView(ShellHost host, ViewGroup parent) {
        this.host = host;
        context = parent.getContext();
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        header = row();
        column.addView(header);
        filters = row();
        HorizontalScrollView filterScroll = new HorizontalScrollView(context);
        filterScroll.addView(filters);
        column.addView(filterScroll);
        list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        if (compact) {
            column.addView(list);
        } else {
            ScrollView scroll = new ScrollView(context);
            scroll.addView(list);
            column.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        }
        draw();
        return column;
    }

    @Override
    public void onAppsChanged(List<AppEntry> apps) {
    }

    @Override
    public void onShow() {
        if (watching) return;
        watching = true;
        NotificationHub.watch(redraw);
        draw();
        // Without access the page offers only buttons, one of which leaves for Android's own page.
        // Betta has root on this image: ask for the access once, quietly, instead.
        if (!NotificationHub.connected() && !autoGrantTried) {
            autoGrantTried = true;
            grantWithRoot();
        }
    }

    /** One silent root grant per process; the buttons stay for a retry. */
    private static boolean autoGrantTried;

    @Override
    public void onHide() {
        watching = false;
        NotificationHub.unwatch(redraw);
    }

    private void draw() {
        if (context == null) return;
        header.removeAllViews();
        filters.removeAllViews();
        list.removeAllViews();
        if (!NotificationHub.connected()) {
            header.addView(text("Betta can't read notifications yet: it needs notification access.", false));
            header.addView(button("Allow with root", this::grantWithRoot));
            header.addView(button("Android's settings", this::openListenerSettings));
            return;
        }
        List<Note> notes = NotificationHub.notes();
        int count = NotificationRules.count(notes);
        header.addView(text(count == 0 ? "No notifications" : count + (count == 1 ? " notification" : " notifications"), false));
        if (count > 0) header.addView(button("Clear all", NotificationHub::dismissAll));

        List<NotificationRules.Group> all = NotificationRules.grouped(notes, null);
        if (all.size() > 1 && !compact) {
            filters.addView(button(filter == null ? "• All" : "All", () -> {
                filter = null;
                draw();
            }));
            for (NotificationRules.Group g : all) {
                String label = g.appLabel + " (" + g.notes.size() + ")";
                filters.addView(button(g.packageName.equals(filter) ? "• " + label : label, () -> {
                    filter = g.packageName;
                    draw();
                }));
            }
        }
        if (filter != null && NotificationRules.grouped(notes, filter).isEmpty()) filter = null;

        int shown = 0;
        for (NotificationRules.Group g : NotificationRules.grouped(notes, compact ? null : filter)) {
            if (compact && shown >= COMPACT_ROWS) break;
            list.addView(text(g.appLabel, true));
            for (Note note : g.notes) {
                if (compact && shown >= COMPACT_ROWS) break;
                list.addView(noteView(note));
                shown++;
            }
        }
        if (compact && count > shown) {
            list.addView(button("Show all " + count, this::showAll));
        }
    }

    private View noteView(Note note) {
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(8);
        box.setPadding(dp(16), pad / 2, 0, pad / 2);
        if (!note.title.isEmpty()) box.addView(text(note.title, true));
        if (!note.text.isEmpty()) box.addView(text(note.text, false));
        TextView when = text(DateUtils.getRelativeTimeSpanString(note.postTime).toString(), false);
        when.setTextColor(context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_text_secondary));
        box.addView(when);
        LinearLayout buttons = row();
        buttons.addView(button("Open", () -> {
            if (!NotificationHub.open(note)) say("Nothing to open for this one.");
        }));
        if (note.clearable) buttons.addView(button("Dismiss", () -> NotificationHub.dismiss(note)));
        for (Notification.Action action : NotificationHub.actions(note)) {
            buttons.addView(button(action.title.toString(), () -> NotificationHub.runAction(action)));
        }
        HorizontalScrollView scroll = new HorizontalScrollView(context);
        scroll.addView(buttons);
        box.addView(scroll);
        return box;
    }

    /**
     * The full list in a dialog, from the compact view.
     */
    private void showAll() {
        NotificationsFeature full = new NotificationsFeature(false);
        LinearLayout holder = new LinearLayout(context);
        View view = full.createView(null, holder);
        full.onShow();
        // The dialog sizes its view to fit; the list needs a height to scroll in.
        FrameLayout frame = new FrameLayout(context);
        frame.addView(view, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(480)));
        Dialogs.show(context, new AlertDialog.Builder(context).setTitle("Notifications").setView(frame).setPositiveButton("Close", null).setOnDismissListener(d -> full.onHide()));
    }

    /**
     * Grants Betta's own listener as root (a fixed command: no typed text).
     */
    private void grantWithRoot() {
        String component = NotificationHub.component(context).flattenToString();
        new Thread(() -> {
            Root.Result result = Root.run("cmd notification allow_listener " + component, 30);
            main.post(() -> say(result.ok() ? "Notification access allowed." : "Couldn't allow it (" + result.output + ")."));
        }, "notifications-grant").start();
    }

    private ShellHost host;

    private void openListenerSettings() {
        // Through the host: in Home the page opens in a window inside Home, not on a flat screen.
        if (host != null) host.startSystemActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        else say("This firmware has no notification access page.");
    }

    private void say(String message) {
        Toast.makeText(context, message, Toast.LENGTH_LONG).show();
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        return row;
    }

    private TextView text(String value, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextColor(context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_text_primary));
        view.setTextSize(15);
        if (bold) view.setTypeface(view.getTypeface(), Typeface.BOLD);
        view.setPadding(0, 0, dp(12), 0);
        return view;
    }

    private Button button(String label, Runnable click) {
        Button button = new Button(context);
        button.setText(label);
        button.setAllCaps(false);
        button.setOnClickListener(v -> click.run());
        return button;
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
