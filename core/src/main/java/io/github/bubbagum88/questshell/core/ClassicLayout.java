package io.github.bubbagum88.questshell.core;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Classic (the Quest 1 and 2 arrangement): a large panel with a sidebar of
 * system surfaces and one surface open at a time, and the bar as a separate
 * rounded strip below. Toasts sit above the panel. Coloured by the theme.
 */
final class ClassicLayout implements ShellLayout {
    static final String ID = "classic";

    @Override public String id() { return ID; }

    @Override public String name() { return "Classic"; }

    private static GradientDrawable rounded(int color, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    @Override
    public View build(Context ui, Theme theme, List<ShellFeature> features, ShellHost host) {
        float dp = ui.getResources().getDisplayMetrics().density;
        LinearLayout root = new LinearLayout(ui);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(theme.bg);
        int pad = Math.round(theme.padding * dp);
        root.setPadding(pad, pad, pad, pad);

        List<ShellFeature> pages = new ArrayList<>();
        List<View> pageViews = new ArrayList<>();
        View toast = null, bar = null;
        FrameLayout content = new FrameLayout(ui);
        for (ShellFeature feature : features) {
            View v = feature.createView(host, content);
            Slot slot = feature.slot();
            if (slot == Slot.TOAST) toast = v;
            else if (slot == Slot.BAR) bar = v;
            else {
                pages.add(feature);
                pageViews.add(v);
                v.setVisibility(View.GONE);
                content.addView(v, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            }
        }
        if (toast != null) root.addView(toast, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // The panel: sidebar + one open surface.
        LinearLayout panel = new LinearLayout(ui);
        panel.setOrientation(LinearLayout.HORIZONTAL);
        panel.setBackground(rounded(theme.surface, theme.radiusPanel * dp));
        LinearLayout sidebar = new LinearLayout(ui);
        sidebar.setOrientation(LinearLayout.VERTICAL);
        sidebar.setBackground(rounded(theme.sidebar, theme.radiusPanel * dp));
        sidebar.setPadding(pad / 2, pad, pad / 2, pad);
        List<TextView> buttons = new ArrayList<>();
        Runnable[] select = new Runnable[1];
        int[] open = {0};
        for (int i = 0; i < pages.size(); i++) {
            final int index = i;
            TextView button = new TextView(ui);
            button.setText(pages.get(i).title());
            button.setTextSize(theme.bodySp);
            button.setGravity(Gravity.CENTER_VERTICAL);
            button.setPadding(pad, pad / 2, pad, pad / 2);
            button.setOnClickListener(x -> { open[0] = index; select[0].run(); });
            buttons.add(button);
            sidebar.addView(button, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        select[0] = () -> {
            for (int i = 0; i < buttons.size(); i++) {
                boolean on = i == open[0];
                TextView b = buttons.get(i);
                b.setTextColor(on ? theme.accentOn : theme.text);
                b.setBackground(on ? rounded(theme.accent, theme.radiusPill * dp) : null);
                pageViews.get(i).setVisibility(on ? View.VISIBLE : View.GONE);
            }
        };
        select[0].run();
        host.setSlotSelector(slot -> {
            for (int i = 0; i < pages.size(); i++) {
                if (pages.get(i).slot() == slot) { open[0] = i; select[0].run(); return; }
            }
        });
        ScrollView sideScroll = new ScrollView(ui);
        sideScroll.addView(sidebar);
        panel.addView(sideScroll, new LinearLayout.LayoutParams(Math.round(200 * dp), ViewGroup.LayoutParams.MATCH_PARENT));
        panel.addView(content, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        LinearLayout.LayoutParams panelParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        panelParams.topMargin = pad / 2;
        root.addView(panel, panelParams);

        // The bar, separate and below.
        if (bar != null) {
            FrameLayout strip = new FrameLayout(ui);
            strip.setBackground(rounded(theme.dockBg, theme.radiusPill * dp));
            strip.setPadding(pad, pad / 2, pad, pad / 2);
            strip.addView(bar);
            LinearLayout.LayoutParams stripParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            stripParams.topMargin = pad;
            root.addView(strip, stripParams);
        }
        ThemeApply.apply(root, theme);
        return root;
    }
}
