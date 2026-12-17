package io.github.bubbagum88.betta.home;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.bubbagum88.questshell.core.AppWindowRules;
import io.github.bubbagum88.questshell.core.Theme;

import java.util.List;

/**
 * The per-app window list, as stock's app menu shows it (SystemUX app menu, quest1-DECOMP
 * rewrite checklist, PR 101): opened from an app's bar tile when the app has open windows, a flat
 * panel 216 dp wide whose height wraps its rows, every corner at the panel radius, in the shell's
 * theme. One row per window: the app's icon, its name, its state. Tapping a row restores the
 * window if it was put away, and puts it away if it was shown.
 *
 * What the decomp reading did not give, and is Betta's own choice here: the row height (48 dp, the
 * control bar's), the font sizes, and that the list closes after a tap.
 */
final class AppWindowList extends LinearLayout {
    static final int WIDTH_DP = AppWindowRules.WIDTH_DP, ROW_DP = AppWindowRules.ROW_DP, PAD_DP = AppWindowRules.PAD_DP;

    /** One window of the app. */
    static final class Row {
        final String label;
        final Drawable icon;
        final boolean minimized;
        final int displayId;

        Row(String label, Drawable icon, boolean minimized, int displayId) {
            this.label = label;
            this.icon = icon;
            this.minimized = minimized;
            this.displayId = displayId;
        }
    }

    /** A tapped row's window: put it away, or bring it back. */
    interface OnRow {
        void toggle(int displayId, boolean wasMinimized);
    }

    /** The panel's height in px for this many rows (160 dpi: 1 dp = 1 px). */
    static int heightFor(int rows) {
        return AppWindowRules.heightDp(rows);
    }

    AppWindowList(Context ui, Theme theme, List<Row> rows, OnRow onRow) {
        super(ui);
        float d = ui.getResources().getDisplayMetrics().density;
        setOrientation(VERTICAL);
        setBackgroundColor(theme.bg);   // the panel's corner mask rounds it
        setPadding(0, Math.round(PAD_DP * d), 0, Math.round(PAD_DP * d));
        for (Row r : rows) addView(row(ui, theme, r, onRow, d),
                new LayoutParams(LayoutParams.MATCH_PARENT, Math.round(ROW_DP * d)));
    }

    private static View row(Context ui, Theme theme, Row r, OnRow onRow, float d) {
        LinearLayout row = new LinearLayout(ui);
        row.setOrientation(HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Math.round(16 * d), 0, Math.round(16 * d), 0);
        StateListDrawable bg = new StateListDrawable();   // the dock's overlays: pressed 10 %, hover 20 %
        bg.addState(new int[] {android.R.attr.state_pressed}, new ColorDrawable(0x19FFFFFF));
        bg.addState(new int[] {android.R.attr.state_hovered}, new ColorDrawable(0x33FFFFFF));
        bg.addState(new int[] {}, new ColorDrawable(0));
        row.setBackground(bg);
        row.setClickable(true);

        ImageView icon = new ImageView(ui);
        icon.setImageDrawable(r.icon);
        row.addView(icon, new LayoutParams(Math.round(28 * d), Math.round(28 * d)));

        TextView name = new TextView(ui);
        name.setText(r.label);
        name.setTextColor(theme.text);
        name.setTextSize(14);
        name.setTypeface(Typeface.DEFAULT);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        LayoutParams np = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        np.leftMargin = Math.round(12 * d);
        row.addView(name, np);

        TextView state = new TextView(ui);
        state.setText(r.minimized ? "Hidden" : "Open");
        state.setTextColor(theme.textMuted);
        state.setTextSize(12);
        LayoutParams sp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        sp.leftMargin = Math.round(8 * d);
        row.addView(state, sp);

        row.setOnClickListener(v -> onRow.toggle(r.displayId, r.minimized));
        return row;
    }
}
