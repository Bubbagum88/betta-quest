package io.github.bubbagum88.questshell.settings;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;

import io.github.bubbagum88.questshell.core.Theme;
import io.github.bubbagum88.questshell.core.Themes;

import java.util.function.Consumer;

/** Small view helpers shared by the sections. */
final class Ui {
    private Ui() {}

    static LinearLayout column(Context context) {
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(16 * context.getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad, pad, pad);
        return box;
    }

    static TextView text(Context context, String text) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextColor(context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_text_primary));
        view.setTextIsSelectable(true);
        return view;
    }

    /**
     * A settings row with a switch showing {@code on}; {@code changed} gets
     * the new value, only when it differs from the shown one. Drawn like the
     * v50 panel's newer set (quest1-DECOMP spec 59 sections 3 and 5): the row
     * at least 72 tall with 16 / 12 padding, the label in Body 1 on the left,
     * and on the right a 40 × 24 pill track (white 10 % off, the primary
     * control colour on) with a 20 dp knob 2 in from the edge. Betta's own
     * drawing; colours from the current theme.
     */
    static Switch toggle(Context context, String label, boolean on, Consumer<Boolean> changed) {
        Switch view = new Switch(context);
        view.setText(label);
        view.setTextColor(context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_text_primary));
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, ROW_TEXT_SP);
        view.setMinHeight(dp(context, ROW_MIN_HEIGHT));
        view.setPadding(dp(context, ROW_PADDING_H), dp(context, ROW_PADDING_V),
                dp(context, ROW_PADDING_H), dp(context, ROW_PADDING_V));
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setSwitchPadding(dp(context, ROW_ACTION_GAP));
        styleSwitch(context, view, Themes.current(context));
        view.setChecked(on);
        boolean[] shown = {on};
        view.setOnCheckedChangeListener((button, checked) -> {
            if (checked == shown[0]) return;
            shown[0] = checked;
            changed.accept(checked);
        });
        return view;
    }

    /** Row sizes, dp (spec 59 section 5, Rows). */
    static final int ROW_MIN_HEIGHT = 72;
    static final int ROW_PADDING_H = 16;
    static final int ROW_PADDING_V = 12;
    static final int ROW_ACTION_GAP = 12;
    /** Body 1, sp (spec 59 section 2). */
    static final int ROW_TEXT_SP = 14;
    /** Toggle, dp (spec 59 section 3, newer set). */
    static final int TOGGLE_WIDTH = 40;
    static final int TOGGLE_HEIGHT = 24;
    static final int TOGGLE_KNOB = 20;
    static final int TOGGLE_KNOB_MARGIN = 2;
    /** Off track: white 10 % (spec 59 section 2, inactive control). */
    static final int TOGGLE_OFF = 0x19FFFFFF;

    /** Betta's pill track and round knob on {@code view}, in {@code theme}'s colours. */
    static void styleSwitch(Context context, Switch view, Theme theme) {
        GradientDrawable knob = new GradientDrawable();
        knob.setShape(GradientDrawable.OVAL);
        knob.setColor(theme.text);
        knob.setSize(dp(context, TOGGLE_KNOB), dp(context, TOGGLE_KNOB));
        Drawable thumb = new InsetDrawable(knob, dp(context, TOGGLE_KNOB_MARGIN));
        view.setThumbDrawable(thumb);

        StateListDrawable track = new StateListDrawable();
        track.addState(new int[] {android.R.attr.state_checked}, pill(context, theme.accent));
        track.addState(new int[] {}, pill(context, TOGGLE_OFF));
        view.setTrackDrawable(track);
        view.setThumbTintList(null);
        view.setTrackTintList(null);
        view.setSwitchMinWidth(dp(context, TOGGLE_WIDTH));
    }

    private static GradientDrawable pill(Context context, int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(context, TOGGLE_HEIGHT / 2));
        d.setSize(dp(context, TOGGLE_WIDTH), dp(context, TOGGLE_HEIGHT));
        return d;
    }

    static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    /**
     * A labelled drop-down of {@code options}, showing the one at
     * {@code selected} (or nothing chosen when -1). {@code picked} gets the
     * value the user picks; picking the shown one again does nothing.
     */
    static View choice(Context context, String label, RootOptions.Option[] options, int selected,
                       Consumer<String> picked) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(context, ROW_MIN_HEIGHT));
        row.setPadding(dp(context, ROW_PADDING_H), dp(context, ROW_PADDING_V),
                dp(context, ROW_PADDING_H), dp(context, ROW_PADDING_V));
        TextView name = text(context, label);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, ROW_TEXT_SP);
        name.setTextIsSelectable(false);
        row.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        String[] labels = new String[options.length + 1];
        labels[0] = selected < 0 ? "(other)" : "-";
        for (int i = 0; i < options.length; i++) labels[i + 1] = options[i].label;
        Spinner spinner = new Spinner(context);
        spinner.setAdapter(new ArrayAdapter<>(context, android.R.layout.simple_spinner_dropdown_item, labels));
        int shown = selected < 0 ? 0 : selected + 1;
        spinner.setSelection(shown, false);
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position == shown || position == 0) return;
                picked.accept(options[position - 1].value);
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
        row.addView(spinner);
        return row;
    }
}
