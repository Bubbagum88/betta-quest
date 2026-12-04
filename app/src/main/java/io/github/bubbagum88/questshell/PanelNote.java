package io.github.bubbagum88.questshell;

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
 * The screen of a SystemUX panel Betta has not rebuilt yet: its name and
 * what it will hold. Shown instead of hiding the panel (isaac, 2026-12-04:
 * no hidden tiles), until the panel's own screen lands from its spec.
 */
final class PanelNote implements ShellFeature {
    private final String title;
    private final String note;

    PanelNote(String title, String note) {
        this.title = title;
        this.note = note;
    }

    @Override public String title() { return title; }

    @Override public boolean fillsSpace() { return true; }

    @Override
    public View createView(ShellHost host, ViewGroup parent) {
        Context context = parent.getContext();
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        int pad = Math.round(24 * context.getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad, pad, pad);
        TextView name = new TextView(context);
        name.setText(title);
        name.setTextSize(24);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setGravity(Gravity.CENTER);
        box.addView(name);
        TextView text = new TextView(context);
        text.setText(note);
        text.setTextSize(16);
        text.setGravity(Gravity.CENTER);
        box.addView(text);
        return box;
    }

    @Override public void onAppsChanged(List<AppEntry> apps) {}
}
