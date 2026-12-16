package io.github.bubbagum88.questshell.core;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.content.res.ColorStateList;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

/**
 * Recolours a built view tree with a {@link Theme}. The features still draw
 * with the stock palette in colors.xml; this maps those palette colours onto
 * the theme's roles, so every feature follows the theme without each being
 * rewritten at once. Features should move to reading the Theme directly over
 * time, and this shrinks as they do.
 */
public final class ThemeApply {
    private ThemeApply() {}

    /** The theme role a stock palette colour stands for, or {@code color} if it is none of them. */
    static int map(int color, int stockPrimary, int stockSecondary, int stockAccent, Theme theme) {
        if (color == stockPrimary) return theme.text;
        if (color == stockSecondary) return theme.textMuted;
        if (color == stockAccent) return theme.accent;
        return color;
    }

    /** The theme fill for a stock shape fill (dock, tile, active pill), or {@code color} if it is none of them. */
    static int mapFill(int color, int stockDock, int stockTile, int stockPill, Theme theme) {
        if (color == stockDock) return theme.dockBg;
        if (color == stockTile) return theme.tileBg;
        if (color == stockPill) return theme.accent;
        return color;
    }

    public static void apply(View root, Theme theme) {
        Context c = root.getContext();
        int primary = c.getColor(R.color.vr_text_primary);
        int secondary = c.getColor(R.color.vr_text_secondary);
        int accent = c.getColor(R.color.vr_text_accent);
        int[] fills = {c.getColor(R.color.vr_dock_bg), c.getColor(R.color.vr_btn_secondary),
                c.getColor(R.color.vr_pill_active)};
        walk(root, theme, primary, secondary, accent, fills);
    }

    private static void walk(View v, Theme theme, int p, int s, int a, int[] fills) {
        if (v instanceof TextView) {
            TextView t = (TextView) v;
            int now = t.getCurrentTextColor();
            int next = map(now, p, s, a, theme);
            if (next != now) t.setTextColor(next);
        }
        Drawable bg = v.getBackground();
        if (bg instanceof GradientDrawable) {
            ColorStateList list = ((GradientDrawable) bg).getColor();
            if (list != null) {
                int now = list.getDefaultColor();
                int next = mapFill(now, fills[0], fills[1], fills[2], theme);
                if (next != now) {
                    GradientDrawable own = (GradientDrawable) bg.mutate();
                    own.setColor(next);
                }
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) walk(g.getChildAt(i), theme, p, s, a, fills);
        }
    }
}
