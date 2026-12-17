package io.github.bubbagum88.questshell.destination;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The pause panel's buttons in the stock v50 look (spec 59 colours, sizes
 * from the decomp's pause layout): 40-tall pill buttons with corner 20
 * (accent 0064E0 for the primary one, card white 10 % for the secondary),
 * and the 82 x 68 rectangular button (corner 16, card on media 344854, a 24
 * glyph above a label 4 apart). Hover adds white 20 %, press white 10 %.
 */
final class PauseButtons {
    static final int ACCENT = 0xFF0064E0, CARD = 0x19FFFFFF, CARD_ON_MEDIA = 0xFF344854,
            TEXT = 0xFFF1F4F7, HOVER = 0x33FFFFFF, PRESSED = 0x19FFFFFF;

    private PauseButtons() {}

    static void pill(Button b, boolean primary) {
        float d = b.getResources().getDisplayMetrics().density;
        b.setStateListAnimator(null);
        b.setElevation(0f);
        b.setBackgroundTintList(null);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTextColor(ColorStateList.valueOf(TEXT));
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        int pad = Math.round(10 * d);
        b.setPadding(pad, 0, pad, 0);
        b.setBackground(states(primary ? ACCENT : CARD, 20 * d));
    }

    static View rectangle(Context context, String label, View.OnClickListener click) {
        float d = context.getResources().getDisplayMetrics().density;
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackground(states(CARD_ON_MEDIA, 16 * d));
        box.setClickable(true);
        box.setFocusable(true);
        box.setOnClickListener(click);
        box.setLayoutParams(new LinearLayout.LayoutParams(Math.round(82 * d), Math.round(68 * d)));
        View glyph = new CameraGlyph(context);
        box.addView(glyph, new LinearLayout.LayoutParams(Math.round(24 * d), Math.round(24 * d)));
        TextView text = new TextView(context);
        text.setText(label);
        text.setTextColor(TEXT);
        text.setTextSize(12);
        text.setSingleLine(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Math.round(4 * d);
        box.addView(text, lp);
        return box;
    }

    /** The 40 round icon button (back): card fill, hover and press overlays. */
    static Drawable roundButton(Context context) {
        return states(CARD, 20 * context.getResources().getDisplayMetrics().density);
    }

    /** A fill with the hover and press overlays at the same corner. */
    private static Drawable states(int color, float radius) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, layered(color, PRESSED, radius));
        s.addState(new int[]{android.R.attr.state_hovered}, layered(color, HOVER, radius));
        s.addState(new int[]{}, round(color, radius));
        return s;
    }

    private static Drawable layered(int base, int overlay, float radius) {
        return new LayerDrawable(new Drawable[]{round(base, radius), round(overlay, radius)});
    }

    private static GradientDrawable round(int color, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radius);
        return g;
    }

    /** Betta's own camera glyph (body, lens, viewfinder bump), drawn in code. */
    static final class CameraGlyph extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint hole = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        CameraGlyph(Context context) {
            super(context);
            fill.setColor(TEXT);
            hole.setColor(CARD_ON_MEDIA);
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            r.set(w * 0.34f, h * 0.18f, w * 0.66f, h * 0.36f);
            c.drawRoundRect(r, w * 0.04f, w * 0.04f, fill);
            r.set(w * 0.08f, h * 0.28f, w * 0.92f, h * 0.84f);
            c.drawRoundRect(r, w * 0.1f, w * 0.1f, fill);
            c.drawCircle(w * 0.5f, h * 0.56f, w * 0.19f, hole);
            c.drawCircle(w * 0.5f, h * 0.56f, w * 0.12f, fill);
        }
    }
}
