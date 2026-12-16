package io.github.bubbagum88.questshell.quicksettings;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.bubbagum88.questshell.core.Theme;

import java.util.function.IntConsumer;

/**
 * The stock quick-settings controls in Betta's own code (sizes from the stock
 * layout and spec 59's newer dark set): the 112 x 40 pill toggle, the 40-tall
 * large slider with a 40 thumb and an icon at its start, the 132-tall tile,
 * and a 40-tall borderless header button. Glyphs are Betta's own, drawn with
 * Canvas.
 */
final class QsWidgets {
    private QsWidgets() {}

    // Spec 59 section 2: inactive control white 10 %, hover white 20 %, pressed white 10 %.
    static final int INACTIVE = 0x19FFFFFF;
    static final int HOVER = 0x33FFFFFF;
    static final int DISABLED_TEXT = 0x4CFFFFFF;
    static final int SECONDARY_TEXT = 0x99FFFFFF;
    /** Stock's mic, face and eye toggles use a "danger" background when on: negative fill. */
    static final int NEGATIVE_FILL = 0xFFB92328;

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    // ---------------------------------------------------------------- glyphs

    enum Glyph { MIC, MIC_OFF, RESET_VIEW, NIGHT, DND, HANDS, BLUETOOTH, DEBUG, WIFI, GUARDIAN, VOLUME, BRIGHTNESS,
        SETTINGS, BATTERY, CONTROLLER_L, CONTROLLER_R }

    static final class GlyphView extends View {
        private Glyph glyph;
        private int color;
        private float level = 1f;   // battery fill
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        GlyphView(Context c, Glyph glyph, int color) {
            super(c);
            this.glyph = glyph;
            this.color = color;
        }

        void set(Glyph g, int color) { this.glyph = g; this.color = color; invalidate(); }

        void setColor(int color) { this.color = color; invalidate(); }

        void setLevel(float level) { this.level = Math.max(0f, Math.min(1f, level)); invalidate(); }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), u = Math.min(w, h) / 24f, cx = w / 2f, cy = h / 2f;
            p.setColor(color);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2f * u);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            switch (glyph) {
                case MIC:
                case MIC_OFF:
                    c.drawRoundRect(new RectF(cx - 3 * u, cy - 9 * u, cx + 3 * u, cy + 3 * u), 3 * u, 3 * u, p);
                    c.drawArc(new RectF(cx - 7 * u, cy - 6 * u, cx + 7 * u, cy + 6 * u), 0, 180, false, p);
                    c.drawLine(cx, cy + 6 * u, cx, cy + 9 * u, p);
                    if (glyph == Glyph.MIC_OFF) c.drawLine(cx - 8 * u, cy - 9 * u, cx + 8 * u, cy + 9 * u, p);
                    break;
                case RESET_VIEW: {   // four arrows out from a centre dot
                    float a = 8 * u, b = 3 * u;
                    c.drawLine(cx - a, cy, cx + a, cy, p);
                    c.drawLine(cx, cy - a, cx, cy + a, p);
                    float[][] tips = {{cx - a, cy, 1, 0}, {cx + a, cy, -1, 0}, {cx, cy - a, 0, 1}, {cx, cy + a, 0, -1}};
                    for (float[] t : tips) {
                        float dx = t[2], dy = t[3];
                        c.drawLine(t[0], t[1], t[0] + dx * b + dy * b, t[1] + dy * b + dx * b, p);
                        c.drawLine(t[0], t[1], t[0] + dx * b - dy * b, t[1] + dy * b - dx * b, p);
                    }
                    break;
                }
                case NIGHT: {        // crescent
                    Path m = new Path();
                    m.addCircle(cx, cy, 8 * u, Path.Direction.CW);
                    Path cut = new Path();
                    cut.addCircle(cx + 5 * u, cy - 4 * u, 7 * u, Path.Direction.CW);
                    m.op(cut, Path.Op.DIFFERENCE);
                    p.setStyle(Paint.Style.FILL);
                    c.drawPath(m, p);
                    break;
                }
                case DND:            // circle with a bar
                    c.drawCircle(cx, cy, 8.5f * u, p);
                    c.drawLine(cx - 4.5f * u, cy, cx + 4.5f * u, cy, p);
                    break;
                case HANDS:          // open palm: four fingers and a thumb
                    for (int i = 0; i < 4; i++) {
                        float x = cx - 4.5f * u + i * 3f * u;
                        c.drawLine(x, cy + 1 * u, x, cy - (i == 0 || i == 3 ? 6 : 8) * u, p);
                    }
                    c.drawLine(cx - 4.5f * u, cy + 1 * u, cx - 8 * u, cy - 2 * u, p);
                    c.drawArc(new RectF(cx - 5.5f * u, cy - 2 * u, cx + 5.5f * u, cy + 9 * u), 0, 180, false, p);
                    break;
                case BLUETOOTH: {
                    Path b = new Path();
                    b.moveTo(cx - 5 * u, cy - 5 * u);
                    b.lineTo(cx + 5 * u, cy + 4 * u);
                    b.lineTo(cx, cy + 9 * u);
                    b.lineTo(cx, cy - 9 * u);
                    b.lineTo(cx + 5 * u, cy - 4 * u);
                    b.lineTo(cx - 5 * u, cy + 5 * u);
                    c.drawPath(b, p);
                    break;
                }
                case DEBUG:          // </>
                    c.drawLine(cx - 4 * u, cy - 6 * u, cx - 9 * u, cy, p);
                    c.drawLine(cx - 9 * u, cy, cx - 4 * u, cy + 6 * u, p);
                    c.drawLine(cx + 4 * u, cy - 6 * u, cx + 9 * u, cy, p);
                    c.drawLine(cx + 9 * u, cy, cx + 4 * u, cy + 6 * u, p);
                    c.drawLine(cx + 2 * u, cy - 8 * u, cx - 2 * u, cy + 8 * u, p);
                    break;
                case WIFI:
                    for (int i = 1; i <= 3; i++) {
                        float r = i * 4.5f * u;
                        c.drawArc(new RectF(cx - r, cy + 6 * u - r, cx + r, cy + 6 * u + r), 225, 90, false, p);
                    }
                    p.setStyle(Paint.Style.FILL);
                    c.drawCircle(cx, cy + 6 * u, 1.5f * u, p);
                    break;
                case GUARDIAN: {     // a floor ring under a standing figure
                    c.drawOval(new RectF(cx - 9 * u, cy + 3 * u, cx + 9 * u, cy + 9 * u), p);
                    c.drawCircle(cx, cy - 7 * u, 2 * u, p);
                    c.drawLine(cx, cy - 4 * u, cx, cy + 5 * u, p);
                    break;
                }
                case VOLUME: {
                    Path s = new Path();
                    s.moveTo(cx - 8 * u, cy - 3 * u);
                    s.lineTo(cx - 4 * u, cy - 3 * u);
                    s.lineTo(cx + 1 * u, cy - 7 * u);
                    s.lineTo(cx + 1 * u, cy + 7 * u);
                    s.lineTo(cx - 4 * u, cy + 3 * u);
                    s.lineTo(cx - 8 * u, cy + 3 * u);
                    s.close();
                    c.drawPath(s, p);
                    c.drawArc(new RectF(cx - 1 * u, cy - 5 * u, cx + 7 * u, cy + 5 * u), -50, 100, false, p);
                    break;
                }
                case BRIGHTNESS:
                    c.drawCircle(cx, cy, 4 * u, p);
                    for (int i = 0; i < 8; i++) {
                        double a = i * Math.PI / 4;
                        c.drawLine(cx + (float) Math.cos(a) * 7 * u, cy + (float) Math.sin(a) * 7 * u,
                                cx + (float) Math.cos(a) * 9 * u, cy + (float) Math.sin(a) * 9 * u, p);
                    }
                    break;
                case SETTINGS:
                    c.drawCircle(cx, cy, 3.5f * u, p);
                    for (int i = 0; i < 6; i++) {
                        double a = i * Math.PI / 3;
                        c.drawLine(cx + (float) Math.cos(a) * 6.5f * u, cy + (float) Math.sin(a) * 6.5f * u,
                                cx + (float) Math.cos(a) * 9 * u, cy + (float) Math.sin(a) * 9 * u, p);
                    }
                    break;
                case BATTERY: {
                    RectF body = new RectF(cx - 9 * u, cy - 5 * u, cx + 7 * u, cy + 5 * u);
                    c.drawRoundRect(body, 2 * u, 2 * u, p);
                    c.drawLine(cx + 9 * u, cy - 2 * u, cx + 9 * u, cy + 2 * u, p);
                    p.setStyle(Paint.Style.FILL);
                    float inner = (body.width() - 4 * u) * level;
                    c.drawRect(body.left + 2 * u, body.top + 2 * u, body.left + 2 * u + inner, body.bottom - 2 * u, p);
                    break;
                }
                case CONTROLLER_L:
                case CONTROLLER_R: {   // a ring with a grip, mirrored for the left hand
                    float s = glyph == Glyph.CONTROLLER_L ? -1 : 1;
                    c.drawCircle(cx - s * 2 * u, cy - 3 * u, 6 * u, p);
                    c.drawLine(cx + s * 1 * u, cy + 2 * u, cx + s * 4 * u, cy + 9 * u, p);
                    break;
                }
            }
        }
    }

    // ---------------------------------------------------------------- pill toggle

    /** Stock toggle: 112 x 40, pill, icon centred; selected = active control colour. */
    static final class Toggle extends LinearLayout {
        final GlyphView icon;
        private final Theme theme;
        private final boolean danger;
        private boolean on;
        private final GradientDrawable bg = new GradientDrawable();

        Toggle(Context c, Theme theme, Glyph glyph, boolean danger, String label) {
            super(c);
            this.theme = theme;
            this.danger = danger;
            setGravity(Gravity.CENTER);
            setContentDescription(label);
            bg.setCornerRadius(dp(c, 20));
            setBackground(bg);
            icon = new GlyphView(c, glyph, theme.text);
            addView(icon, new LayoutParams(dp(c, 24), dp(c, 24)));
            setClickable(true);
            setFocusable(true);
            hoverable(this);
            paint();
        }

        void setOn(boolean on) { this.on = on; paint(); }

        boolean isOn() { return on; }

        @Override public void setEnabled(boolean enabled) { super.setEnabled(enabled); paint(); }

        @Override public void setHovered(boolean hovered) { super.setHovered(hovered); paint(); }

        private void paint() {
            int fill = on ? (danger ? NEGATIVE_FILL : theme.accent) : INACTIVE;
            if (isHovered() && isEnabled()) fill = blend(fill, HOVER);
            bg.setColor(fill);
            icon.setColor(isEnabled() ? theme.text : DISABLED_TEXT);
        }
    }

    // ---------------------------------------------------------------- large slider

    /** Stock large slider: 40 tall, corner 20, thumb 40, level icon at the start. */
    static final class Slider extends View {
        private final Theme theme;
        private final Glyph glyph;
        private final int max;
        private int value;
        private boolean dragging;
        private IntConsumer onChange;
        private Runnable onRelease;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final GlyphView iconPainter;

        Slider(Context c, Theme theme, Glyph glyph, int max) {
            super(c);
            this.theme = theme;
            this.glyph = glyph;
            this.max = max;
            iconPainter = new GlyphView(c, glyph, theme.text);
            setClickable(true);
            setFocusable(true);
            hoverable(this);
        }

        void onChange(IntConsumer listener) { this.onChange = listener; }

        void onRelease(Runnable r) { this.onRelease = r; }

        void setValue(int v) {
            if (dragging) return;
            value = Math.max(0, Math.min(max, v));
            invalidate();
        }

        int value() { return value; }

        boolean dragging() { return dragging; }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (!isEnabled()) return false;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    dragging = true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    // fall through
                case MotionEvent.ACTION_MOVE: {
                    float r = getHeight() / 2f;
                    float f = (e.getX() - r) / Math.max(1f, getWidth() - 2 * r);
                    int v = Math.round(Math.max(0f, Math.min(1f, f)) * max);
                    if (v != value) {
                        value = v;
                        invalidate();
                        if (onChange != null) onChange.accept(v);
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    dragging = false;
                    if (onRelease != null) onRelease.run();
                    return true;
                default:
                    return super.onTouchEvent(e);
            }
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), r = h / 2f;
            p.setStyle(Paint.Style.FILL);
            p.setColor(isHovered() ? blend(INACTIVE, HOVER) : INACTIVE);
            c.drawRoundRect(0, 0, w, h, r, r, p);
            float f = max == 0 ? 0 : (float) value / max;
            float thumbX = r + f * (w - 2 * r);
            p.setColor(isEnabled() ? theme.accent : DISABLED_TEXT);
            c.drawRoundRect(0, 0, thumbX + r, h, r, r, p);   // filled part ends under the 40 thumb
            p.setColor(theme.text);
            c.drawCircle(thumbX, r, r - dp(getContext(), 4), p);
            // The level icon sits at the start, inside the filled part (stock levelIcon).
            int s = dp(getContext(), 24);
            c.save();
            c.translate((h - s) / 2f, (h - s) / 2f);
            iconPainter.layout(0, 0, s, s);
            iconPainter.setColor(isEnabled() ? theme.text : DISABLED_TEXT);
            iconPainter.draw(c);
            c.restore();
        }
    }

    // ---------------------------------------------------------------- tile

    /** Stock tile button: 132 tall (max), card corner 16, icon top-left, large title and a subtitle. */
    static final class Tile extends LinearLayout {
        final GlyphView icon;
        final TextView title, subtitle;
        private final GradientDrawable bg = new GradientDrawable();

        Tile(Context c, Theme theme, Glyph glyph, String titleText) {
            super(c);
            setOrientation(VERTICAL);
            int pad = dp(c, 16);
            setPadding(pad, pad, pad, pad);
            bg.setCornerRadius(dp(c, 16));
            bg.setColor(INACTIVE);
            setBackground(bg);
            icon = new GlyphView(c, glyph, theme.text);
            addView(icon, new LayoutParams(dp(c, 24), dp(c, 24)));
            View spacer = new View(c);
            addView(spacer, new LayoutParams(1, 0, 1f));
            title = text(c, titleText, theme.text, 20, true);   // H3 20/24
            addView(title);
            subtitle = text(c, "", SECONDARY_TEXT, 14, false); // Body 1
            addView(subtitle);
            setClickable(true);
            setFocusable(true);
            hoverable(this);
            setContentDescription(titleText);
        }

        @Override public void setHovered(boolean hovered) {
            super.setHovered(hovered);
            bg.setColor(hovered && isEnabled() ? blend(INACTIVE, HOVER) : INACTIVE);
        }

        @Override public void setEnabled(boolean enabled) {
            super.setEnabled(enabled);
            title.setTextColor(enabled ? 0xFFF1F4F7 : DISABLED_TEXT);
        }
    }

    // ---------------------------------------------------------------- header

    /** Stock borderless header button: 40 tall, optional 24 icon, 4 apart, Body 1. */
    static LinearLayout headerButton(Context c, Theme theme, Glyph glyph, TextView label) {
        LinearLayout b = new LinearLayout(c);
        b.setGravity(Gravity.CENTER_VERTICAL);
        int pad = dp(c, 8);
        b.setPadding(pad, 0, pad, 0);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(c, 20));
        bg.setColor(0);
        b.setBackground(bg);
        if (glyph != null) {
            b.addView(new GlyphView(c, glyph, theme.text), new LinearLayout.LayoutParams(dp(c, 24), dp(c, 24)));
            label.setPadding(dp(c, 4), 0, 0, 0);
        }
        b.addView(label);
        b.setMinimumHeight(dp(c, 40));
        b.setClickable(true);
        b.setFocusable(true);
        b.setOnHoverListener((v, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_HOVER_ENTER) bg.setColor(HOVER);
            else if (a == MotionEvent.ACTION_HOVER_EXIT) bg.setColor(0);
            return false;
        });
        return b;
    }

    static TextView text(Context c, String s, int color, float sp, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(sp);
        t.setSingleLine(true);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    private static void hoverable(View v) {
        v.setOnHoverListener((view, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_HOVER_ENTER) view.setHovered(true);
            else if (a == MotionEvent.ACTION_HOVER_EXIT) view.setHovered(false);
            view.invalidate();
            return false;
        });
    }

    /** Source-over of a translucent overlay on a colour (alpha of the base kept). */
    static int blend(int base, int over) {
        float a = ((over >>> 24) & 0xFF) / 255f;
        int r = Math.round(((base >> 16) & 0xFF) * (1 - a) + ((over >> 16) & 0xFF) * a);
        int g = Math.round(((base >> 8) & 0xFF) * (1 - a) + ((over >> 8) & 0xFF) * a);
        int b = Math.round((base & 0xFF) * (1 - a) + (over & 0xFF) * a);
        int baseA = (base >>> 24) & 0xFF;
        int outA = Math.round(baseA + (255 - baseA) * a);
        return (outA << 24) | (r << 16) | (g << 8) | b;
    }
}
