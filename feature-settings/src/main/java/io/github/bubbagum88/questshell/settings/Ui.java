package io.github.bubbagum88.questshell.settings;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;

import io.github.bubbagum88.questshell.core.Theme;
import io.github.bubbagum88.questshell.core.Themes;

import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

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

    /** Buttons and sliders, dp (spec 59 section 3, newer set): pill buttons 40 tall, slider thumb 24, bar 8. */
    static final int BUTTON_HEIGHT = 40;
    static final int BUTTON_PADDING_H = 16;
    static final int SLIDER_THUMB = 24;
    static final int SLIDER_BAR = 8;
    /** Round arrow button on a navigation row, dp (spec 59 section 5). */
    static final int ARROW_SIZE = 36;
    /** Secondary button fill: white 10 % (spec 59 section 2). */
    static final int BUTTON_SECONDARY = 0x19FFFFFF;

    /**
     * Gives {@code button} the newer set's pill look: 40 tall, corner 20,
     * Body 1 text, white 10 % fill for a secondary button or the theme's
     * primary colour for a primary one (spec 59 sections 2 and 3).
     */
    static Button styleButton(Button button, boolean primary) {
        Context context = button.getContext();
        Theme theme = Themes.current(context);
        button.setAllCaps(false);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, ROW_TEXT_SP);
        button.setTextColor(primary ? theme.accentOn : theme.text);
        button.setMinHeight(dp(context, BUTTON_HEIGHT));
        button.setMinimumHeight(dp(context, BUTTON_HEIGHT));
        button.setPadding(dp(context, BUTTON_PADDING_H), 0, dp(context, BUTTON_PADDING_H), 0);
        button.setStateListAnimator(null);
        GradientDrawable fill = new GradientDrawable();
        fill.setColor(primary ? theme.accent : BUTTON_SECONDARY);
        fill.setCornerRadius(dp(context, BUTTON_HEIGHT / 2));
        button.setBackground(fill);
        return button;
    }

    /**
     * A navigation row (stock's arrow action): title and an optional
     * description on the left, a 36 dp round arrow on the right; the whole
     * row opens {@code open}.
     */
    static View arrow(Context context, String title, String description, Runnable open) {
        Theme theme = Themes.current(context);
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(context, ROW_MIN_HEIGHT));
        row.setPadding(dp(context, ROW_PADDING_H), dp(context, ROW_PADDING_V),
                dp(context, ROW_PADDING_H), dp(context, ROW_PADDING_V));
        LinearLayout words = new LinearLayout(context);
        words.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(context);
        name.setText(title);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, ROW_TEXT_SP);
        name.setTextColor(theme.text);
        words.addView(name);
        if (description != null && !description.isEmpty()) {
            TextView note = new TextView(context);
            note.setText(description);
            note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            note.setTextColor(theme.textMuted);
            words.addView(note);
        }
        row.addView(words, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView go = new TextView(context);
        go.setText("\u203A");
        go.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        go.setTextColor(theme.text);
        go.setGravity(Gravity.CENTER);
        GradientDrawable round = new GradientDrawable();
        round.setShape(GradientDrawable.OVAL);
        round.setColor(BUTTON_SECONDARY);
        go.setBackground(round);
        LinearLayout.LayoutParams goLp = new LinearLayout.LayoutParams(dp(context, ARROW_SIZE), dp(context, ARROW_SIZE));
        goLp.leftMargin = dp(context, ROW_ACTION_GAP);
        row.addView(go, goLp);
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(v -> open.run());
        return row;
    }

    /**
     * An info box (stock's info-box block, spec 59): a 12-corner card with 24
     * side margin holding explanatory text and, when {@code learnMore} is
     * non-null, a "Learn more" link that runs it. Hidden (GONE) when
     * {@code visible} is false, as stock's visibility supplier does.
     */
    static View infoBox(Context context, String info, Runnable learnMore, boolean visible) {
        Theme theme = Themes.current(context);
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(context, ROW_PADDING_H), dp(context, ROW_PADDING_V),
                dp(context, ROW_PADDING_H), dp(context, ROW_PADDING_V));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(context, SettingsStyle.INFO_CORNER));
        bg.setColor(SettingsStyle.FILL_WHITE_10);
        box.setBackground(bg);
        TextView body = new TextView(context);
        body.setText(info);
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, SettingsStyle.BODY2);
        body.setTextColor(theme.text);
        box.addView(body);
        if (learnMore != null) {
            TextView link = new TextView(context);
            link.setText("Learn more");
            link.setTextSize(TypedValue.COMPLEX_UNIT_SP, SettingsStyle.BODY2);
            link.setTextColor(theme.text);
            link.setPaintFlags(link.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
            link.setPadding(0, dp(context, 8), 0, 0);
            link.setClickable(true);
            link.setFocusable(true);
            link.setOnClickListener(v -> learnMore.run());
            box.addView(link);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        int side = dp(context, SettingsStyle.INFO_SIDE_MARGIN);
        lp.setMargins(side, dp(context, 8), side, dp(context, 8));
        box.setLayoutParams(lp);
        box.setVisibility(visible ? View.VISIBLE : View.GONE);
        return box;
    }

    /**
     * A slider row (stock's slider action): title and the current value on
     * top, the bar below in the row's bottom area. {@code describe} turns a
     * value into the text shown beside the title. {@code onDrag} hears each
     * new value while dragging (it may be null); {@code onRelease} hears the
     * final value, only when it differs from the start of the touch
     * ({@link SliderRule}).
     */
    static View slider(Context context, String title, SliderRule rule, IntFunction<String> describe,
                       IntConsumer onDrag, IntConsumer onRelease) {
        Theme theme = Themes.current(context);
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setMinimumHeight(dp(context, ROW_MIN_HEIGHT));
        row.setPadding(dp(context, ROW_PADDING_H), dp(context, ROW_PADDING_V),
                dp(context, ROW_PADDING_H), dp(context, ROW_PADDING_V));
        LinearLayout top = new LinearLayout(context);
        top.setOrientation(LinearLayout.HORIZONTAL);
        TextView name = new TextView(context);
        name.setText(title);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, ROW_TEXT_SP);
        name.setTextColor(theme.text);
        top.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView shown = new TextView(context);
        shown.setTextSize(TypedValue.COMPLEX_UNIT_SP, ROW_TEXT_SP);
        shown.setTextColor(theme.textMuted);
        shown.setText(describe.apply(rule.value()));
        top.addView(shown);
        row.addView(top);

        SeekBar bar = new SeekBar(context);
        bar.setMax(rule.max - rule.min);
        bar.setProgress(rule.progress());
        GradientDrawable track = new GradientDrawable();
        track.setColor(BUTTON_SECONDARY);
        track.setCornerRadius(dp(context, SLIDER_BAR / 2));
        GradientDrawable fill = new GradientDrawable();
        fill.setColor(theme.accent);
        fill.setCornerRadius(dp(context, SLIDER_BAR / 2));
        LayerDrawable progress = new LayerDrawable(new Drawable[] {
                track, new ClipDrawable(fill, Gravity.START, ClipDrawable.HORIZONTAL)});
        progress.setId(0, android.R.id.background);
        progress.setId(1, android.R.id.progress);
        bar.setProgressDrawable(progress);
        bar.setMinHeight(dp(context, SLIDER_BAR));
        bar.setMaxHeight(dp(context, SLIDER_BAR));
        GradientDrawable thumb = new GradientDrawable();
        thumb.setShape(GradientDrawable.OVAL);
        thumb.setColor(theme.text);
        thumb.setSize(dp(context, SLIDER_THUMB), dp(context, SLIDER_THUMB));
        bar.setThumb(thumb);
        bar.setSplitTrack(false);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (!fromUser) return;
                Integer v = rule.drag(p);
                if (v == null) return;
                if (v - rule.min != p) s.setProgress(v - rule.min);
                shown.setText(describe.apply(v));
                if (onDrag != null) onDrag.accept(v);
            }
            @Override public void onStartTrackingTouch(SeekBar s) { rule.startTouch(); }
            @Override public void onStopTrackingTouch(SeekBar s) {
                Integer v = rule.release();
                if (v != null && onRelease != null) onRelease.accept(v);
            }
        });
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(context, SLIDER_THUMB + 8));
        barLp.topMargin = dp(context, 8);
        row.addView(bar, barLp);
        return row;
    }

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
        Theme theme = Themes.current(context);
        Spinner spinner = new Spinner(context);
        spinner.setAdapter(new ArrayAdapter<String>(context, android.R.layout.simple_spinner_dropdown_item, labels) {
            @Override public View getView(int position, View convert, android.view.ViewGroup parent) {
                return tint(super.getView(position, convert, parent));
            }
            @Override public View getDropDownView(int position, View convert, android.view.ViewGroup parent) {
                return tint(super.getDropDownView(position, convert, parent));
            }
            private View tint(View v) {
                if (v instanceof TextView) {
                    ((TextView) v).setTextColor(theme.text);
                    ((TextView) v).setTextSize(TypedValue.COMPLEX_UNIT_SP, ROW_TEXT_SP);
                }
                return v;
            }
        });
        // Stock's button look (spec 59): 20 corner pill, white 10 % fill; popup on a 16-corner card.
        GradientDrawable field = new GradientDrawable();
        field.setColor(SettingsStyle.FILL_WHITE_10);
        field.setCornerRadius(dp(context, SettingsStyle.FIELD_CORNER));
        spinner.setBackground(field);
        spinner.setPadding(dp(context, 12), 0, dp(context, 12), 0);
        GradientDrawable popup = new GradientDrawable();
        popup.setColor(theme.tileBg);
        popup.setCornerRadius(dp(context, SettingsStyle.CARD_CORNER));
        spinner.setPopupBackgroundDrawable(popup);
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
