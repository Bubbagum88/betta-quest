package io.github.bubbagum88.questshell.core;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.widget.TextClock;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Navigator (the Quest 3 arrangement): a thin icon rail on the left to pick a
 * system surface, the open surface floating as a card with no big panel behind
 * it, toasts across the top and the bar as a small pill at the bottom. The
 * rail shows a small line glyph for each surface in a round button (SlotGlyph,
 * drawn in code, so it takes any theme colour).
 */
final class NavigatorLayout implements ShellLayout {
    static final String ID = "navigator";

    @Override public String id() { return ID; }

    @Override public String name() { return "Navigator"; }

    private static GradientDrawable shape(int color, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    /**
     * The status row across the top centre (Q3): battery, time and Wi-Fi in
     * Betta's own glyphs. The battery follows the system's sticky broadcast
     * only while the row is on screen.
     */
    private static final class StatusRow extends LinearLayout {
        private final BarGlyph battery;
        private final TextView percent;
        private final BroadcastReceiver changed = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) { show(intent); }
        };

        StatusRow(Context ui, Theme theme, float dp) {
            super(ui);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            int g = Math.round(20 * dp), gap = Math.round(10 * dp);
            battery = new BarGlyph(ui, BarGlyph.Kind.BATTERY, theme.text);
            addView(battery, new LayoutParams(g, g));
            percent = new TextView(ui);
            percent.setTextColor(theme.textMuted);
            percent.setTextSize(theme.labelSp);
            percent.setPadding(Math.round(4 * dp), 0, gap, 0);
            addView(percent);
            TextClock clock = new TextClock(ui);
            clock.setFormat12Hour("h:mm a");
            clock.setFormat24Hour("HH:mm");
            clock.setTextColor(theme.text);
            clock.setTextSize(theme.labelSp);
            clock.setPadding(0, 0, gap, 0);
            addView(clock);
            addView(new BarGlyph(ui, BarGlyph.Kind.WIFI, theme.text), new LayoutParams(g, g));
        }

        private void show(Intent intent) {
            if (intent == null) return;
            int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            if (level < 0 || scale <= 0) return;
            battery.setBattery(level / (float) scale, intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0);
            percent.setText(Math.round(100f * level / scale) + "%");
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            show(getContext().registerReceiver(changed, new IntentFilter(Intent.ACTION_BATTERY_CHANGED)));
        }

        @Override protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            try { getContext().unregisterReceiver(changed); } catch (IllegalArgumentException ignored) { }
        }
    }

    @Override
    public View build(Context ui, Theme theme, List<ShellFeature> features, ShellHost host) {
        float dp = ui.getResources().getDisplayMetrics().density;
        int pad = Math.round(theme.padding * dp);
        LinearLayout root = new LinearLayout(ui);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(theme.bg);
        root.setPadding(pad, pad, pad, pad);

        List<ShellFeature> pages = new ArrayList<>();
        List<View> pageViews = new ArrayList<>();
        View toast = null, bar = null;
        FrameLayout card = new FrameLayout(ui);
        card.setBackground(shape(theme.surface, theme.radiusPanel * dp));
        card.setPadding(pad / 2, pad / 2, pad / 2, pad / 2);
        for (ShellFeature feature : features) {
            View v = feature.createView(host, card);
            Slot slot = feature.slot();
            if (slot == Slot.TOAST) toast = v;
            else if (slot == Slot.BAR) bar = v;
            else {
                pages.add(feature);
                pageViews.add(v);
                v.setVisibility(View.GONE);
                card.addView(v, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            }
        }
        StatusRow status = new StatusRow(ui, theme, dp);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(status, sp);
        if (toast != null) root.addView(toast, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout middle = new LinearLayout(ui);
        middle.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout rail = new LinearLayout(ui);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setGravity(Gravity.CENTER_HORIZONTAL);
        rail.setBackground(shape(theme.sidebar, theme.radiusPill * dp));
        rail.setPadding(pad / 2, pad / 2, pad / 2, pad / 2);
        int size = Math.round(52 * dp);
        List<FrameLayout> buttons = new ArrayList<>();
        List<SlotGlyph> glyphs = new ArrayList<>();
        Runnable[] select = new Runnable[1];
        int[] open = {0};
        for (int i = 0; i < pages.size(); i++) {
            final int index = i;
            String title = pages.get(i).title();
            FrameLayout b = new FrameLayout(ui);
            SlotGlyph glyph = new SlotGlyph(ui, pages.get(i).slot(), theme.text);
            int inset = size / 5;
            b.addView(glyph, new FrameLayout.LayoutParams(size - 2 * inset, size - 2 * inset, Gravity.CENTER));
            b.setContentDescription(title);
            b.setOnClickListener(x -> { open[0] = index; select[0].run(); });
            glyphs.add(glyph);
            buttons.add(b);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
            lp.bottomMargin = pad / 2;
            rail.addView(b, lp);
        }
        select[0] = () -> {
            for (int i = 0; i < buttons.size(); i++) {
                boolean on = i == open[0];
                FrameLayout b = buttons.get(i);
                glyphs.get(i).setColor(on ? theme.accentOn : theme.text);
                b.setBackground(shape(on ? theme.accent : theme.tileBg, theme.radiusPill * dp));
                pageViews.get(i).setVisibility(on ? View.VISIBLE : View.GONE);
            }
        };
        select[0].run();
        host.setSlotSelector(slot -> {
            for (int i = 0; i < pages.size(); i++) {
                if (pages.get(i).slot() == slot) { open[0] = i; select[0].run(); return; }
            }
        });
        LinearLayout.LayoutParams railParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        railParams.gravity = Gravity.CENTER_VERTICAL;
        railParams.rightMargin = pad;
        middle.addView(rail, railParams);
        middle.addView(card, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        mp.topMargin = pad / 2;
        root.addView(middle, mp);

        // A small grab handle above the bottom bar (Q3): one flat rounded bar.
        View handle = new View(ui);
        handle.setBackground(shape(theme.textMuted, 3 * dp));
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(Math.round(56 * dp), Math.round(5 * dp));
        hp.gravity = Gravity.CENTER_HORIZONTAL;
        hp.topMargin = pad;
        root.addView(handle, hp);

        if (bar != null) {
            FrameLayout pill = new FrameLayout(ui);
            pill.setBackground(shape(theme.dockBg, theme.radiusPill * dp));
            pill.setPadding(pad, pad / 2, pad, pad / 2);
            pill.addView(bar);
            LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            pp.gravity = Gravity.CENTER_HORIZONTAL;
            pp.topMargin = pad / 2;
            root.addView(pill, pp);
        }
        ThemeApply.apply(root, theme);
        return root;
    }
}
