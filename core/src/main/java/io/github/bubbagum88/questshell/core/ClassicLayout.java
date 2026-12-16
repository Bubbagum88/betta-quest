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

    /** The active row: accent, a little lighter at the top (same top-lit rule as the Library tiles). */
    private static GradientDrawable activeRow(int accent, float radius) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {Shade.shift(accent, 0.18f), accent});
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
        List<LinearLayout> buttons = new ArrayList<>();
        List<TextView> labels = new ArrayList<>();
        List<SlotGlyph> glyphs = new ArrayList<>();
        TextView title = new TextView(ui);
        Runnable[] select = new Runnable[1];
        int[] open = {0};
        for (int i = 0; i < pages.size(); i++) {
            final int index = i;
            // A row: the surface's own line glyph, then its name (Q2 sidebar).
            LinearLayout button = new LinearLayout(ui);
            button.setOrientation(LinearLayout.HORIZONTAL);
            button.setGravity(Gravity.CENTER_VERTICAL);
            button.setPadding(pad, pad / 2, pad, pad / 2);
            SlotGlyph glyph = new SlotGlyph(ui, pages.get(i).slot(), theme.text);
            int g = Math.round(22 * dp);
            button.addView(glyph, new LinearLayout.LayoutParams(g, g));
            TextView label = new TextView(ui);
            label.setText(pages.get(i).title());
            label.setTextSize(theme.bodySp);
            label.setPadding(pad, 0, 0, 0);
            button.addView(label);
            button.setOnClickListener(x -> { open[0] = index; select[0].run(); });
            buttons.add(button);
            labels.add(label);
            glyphs.add(glyph);
            sidebar.addView(button, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        select[0] = () -> {
            for (int i = 0; i < buttons.size(); i++) {
                boolean on = i == open[0];
                int ink = on ? theme.accentOn : theme.text;
                labels.get(i).setTextColor(ink);
                glyphs.get(i).setColor(ink);
                buttons.get(i).setBackground(on ? activeRow(theme.accent, theme.radiusPill * dp) : null);
                pageViews.get(i).setVisibility(on ? View.VISIBLE : View.GONE);
                if (on) title.setText(pages.get(i).title());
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
        // The open surface, with its name centred on a strip along the bottom.
        LinearLayout main = new LinearLayout(ui);
        main.setOrientation(LinearLayout.VERTICAL);
        main.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        title.setTextColor(theme.textMuted);
        title.setTextSize(theme.labelSp);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, pad / 2, 0, pad / 2);
        main.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        panel.addView(main, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        LinearLayout.LayoutParams panelParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        panelParams.topMargin = pad / 2;
        // The panel is inset so the dock below it reads wider than the panel (Q2).
        panelParams.leftMargin = Math.round(40 * dp);
        panelParams.rightMargin = Math.round(40 * dp);
        root.addView(panel, panelParams);

        // A small grab handle under the panel (Q2): one flat rounded bar.
        View handle = new View(ui);
        handle.setBackground(rounded(theme.textMuted, 3 * dp));
        LinearLayout.LayoutParams handleParams = new LinearLayout.LayoutParams(
                Math.round(56 * dp), Math.round(5 * dp));
        handleParams.gravity = Gravity.CENTER_HORIZONTAL;
        handleParams.topMargin = Math.round(8 * dp);
        root.addView(handle, handleParams);

        // The bar, separate and below.
        if (bar != null) {
            FrameLayout strip = new FrameLayout(ui);
            strip.setBackground(rounded(theme.dockBg, theme.radiusPill * dp));
            strip.setPadding(pad, pad, pad, pad);
            strip.addView(bar);
            LinearLayout.LayoutParams stripParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            stripParams.topMargin = pad / 2;
            root.addView(strip, stripParams);
        }
        ThemeApply.apply(root, theme);
        return root;
    }
}
