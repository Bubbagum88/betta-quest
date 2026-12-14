package io.github.bubbagum88.questshell.core;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;

/** Shared VR-styled buttons for panels and features. */
public final class VrButtons {
    public enum Style {
        PRIMARY(R.color.vr_btn_primary, R.color.vr_btn_primary_hover, R.color.vr_btn_primary_pressed, 14, 46, 22),
        SECONDARY(R.color.vr_btn_secondary, R.color.vr_btn_secondary_hover, R.color.vr_btn_secondary_pressed, 14, 46, 20),
        DANGER(R.color.vr_btn_danger, R.color.vr_btn_danger_hover, R.color.vr_btn_danger_pressed, 14, 46, 20),
        PILL(R.color.vr_btn_secondary, R.color.vr_btn_secondary_hover, R.color.vr_btn_secondary_pressed, 999, 38, 14);

        final int normalRes, hoverRes, pressedRes, radiusDp, minHeightDp, padHDp;

        Style(int normalRes, int hoverRes, int pressedRes, int radiusDp, int minHeightDp, int padHDp) {
            this.normalRes = normalRes;
            this.hoverRes = hoverRes;
            this.pressedRes = pressedRes;
            this.radiusDp = radiusDp;
            this.minHeightDp = minHeightDp;
            this.padHDp = padHDp;
        }
    }

    private VrButtons() {}

    public static Button make(Context context, String label, Style style, View.OnClickListener click) {
        Button b = new Button(context);
        b.setText(label);
        b.setOnClickListener(click);
        apply(b, style);
        return b;
    }

    public static Button make(Context context, String label, View.OnClickListener click) {
        return make(context, label, Style.SECONDARY, click);
    }

    public static void apply(Button b, Style style) {
        Context c = b.getContext();
        float d = c.getResources().getDisplayMetrics().density;
        int padH = Math.round(style.padHDp * d);
        int padV = Math.round(10 * d);

        b.setStateListAnimator(null);
        b.setElevation(0f);
        b.setBackgroundTintList(null);
        b.setAllCaps(false);
        b.setTextColor(new ColorStateList(
                new int[][]{{-android.R.attr.state_enabled}, {}},
                new int[]{c.getColor(R.color.vr_btn_text_disabled), c.getColor(R.color.vr_btn_text)}));
        b.setTextSize(style == Style.PILL ? 13 : 15);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(Math.round(style.minHeightDp * d));
        b.setMinimumHeight(Math.round(style.minHeightDp * d));
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(padH, padV, padH, padV);
        VrDepth.set(b, VrDepth.DEFAULT_DEPTH);
        b.setBackground(background(c, style, d));
        b.setOnTouchListener((v, ev) -> {
            if (!v.isEnabled()) return false;
            int action = ev.getActionMasked();
            float x = ev.getX(), y = ev.getY();
            boolean inside = x >= 0 && x < v.getWidth() && y >= 0 && y < v.getHeight();
            switch (action) {
                case MotionEvent.ACTION_DOWN:
                    v.setPressed(true);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    v.setPressed(inside);
                    if (!inside) v.setHovered(false);
                    return true;
                case MotionEvent.ACTION_UP:
                    boolean click = v.isPressed() && inside;
                    v.setPressed(false);
                    v.setHovered(inside);
                    if (click) v.performClick();
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    v.setPressed(false);
                    v.setHovered(false);
                    return true;
                default:
                    return false;
            }
        });
    }

    public static LinearLayout.LayoutParams gapParams(Context context, int rightDp, int bottomDp) {
        float d = context.getResources().getDisplayMetrics().density;
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = Math.round(rightDp * d);
        lp.bottomMargin = Math.round(bottomDp * d);
        return lp;
    }

    private static Drawable background(Context c, Style s, float d) {
        float radius = s.radiusDp * d;

        int normal = c.getColor(s.normalRes);
        int hover = c.getColor(s.hoverRes);
        int pressed = c.getColor(s.pressedRes);

        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{-android.R.attr.state_enabled}, shape(c.getColor(R.color.vr_btn_text_disabled), radius));
        states.addState(new int[]{android.R.attr.state_pressed}, shape(pressed, radius));
        states.addState(new int[]{android.R.attr.state_hovered}, shape(hover, radius));
        states.addState(new int[]{android.R.attr.state_focused}, shape(hover, radius));
        states.addState(new int[]{}, shape(normal, radius));
        return states;
    }

    private static GradientDrawable shape(int fill, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(radius);
        return g;
    }
}
