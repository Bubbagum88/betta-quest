package io.github.bubbagum88.questshell.notifications;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.bubbagum88.questshell.core.AppEntry;
import io.github.bubbagum88.questshell.core.ShellFeature;
import io.github.bubbagum88.questshell.core.ShellHost;

import java.util.List;

/**
 * The toast slot (spec 13): the newest toast-worthy notification for a few
 * seconds, then the next queued one. Clicking it opens what it points to.
 * While Betta is not the bar it shows only in Betta's own window or panel;
 * Meta's toasts keep working on Meta's bar. Takes no room when empty.
 */
public final class ToastFeature implements ShellFeature {
    private LinearLayout box;
    private TextView app, body;
    private boolean watching;
    private final Runnable redraw = this::draw;

    @Override public io.github.bubbagum88.questshell.core.Slot slot() { return io.github.bubbagum88.questshell.core.Slot.TOAST; }
    @Override public String title() { return ""; }

    @Override public boolean fillsSpace() { return false; }

    @Override
    public View createView(ShellHost host, ViewGroup parent) {
        Context context = parent.getContext();
        float density = context.getResources().getDisplayMetrics().density;
        box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setBackgroundColor(context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_dock_bg));
        int pad = Math.round(10 * density);
        box.setPadding(pad, pad, pad, pad);
        app = new TextView(context);
        app.setTextColor(context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_text_accent));
        app.setTextSize(13);
        body = new TextView(context);
        body.setTextColor(context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_text_primary));
        body.setTextSize(15);
        body.setTypeface(body.getTypeface(), Typeface.BOLD);
        body.setMaxLines(2);
        box.addView(app);
        box.addView(body);
        box.setOnClickListener(v -> {
            Note note = NotificationHub.toast();
            if (note != null) NotificationHub.open(note);
        });
        draw();
        return box;
    }

    @Override public void onAppsChanged(List<AppEntry> apps) {}

    @Override
    public void onShow() {
        if (watching) return;
        watching = true;
        NotificationHub.watch(redraw);
        draw();
    }

    @Override
    public void onHide() {
        watching = false;
        NotificationHub.unwatch(redraw);
    }

    private void draw() {
        if (box == null) return;
        Note note = NotificationHub.toast();
        if (note == null) {
            box.setVisibility(View.GONE);
            return;
        }
        app.setText(note.appLabel);
        body.setText(note.title.isEmpty() ? note.text
                : note.text.isEmpty() ? note.title : note.title + ": " + note.text);
        box.setVisibility(View.VISIBLE);
    }
}
