package io.github.bubbagum88.questshell.core;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/**
 * Betta's own simple glyphs for the bar's status and debug controls, drawn
 * with Canvas so they take any colour and size. Generic shapes of the usual
 * concepts (spec 51 section 4), not copies of anyone's artwork.
 */
public final class BarGlyph extends View {
    public enum Kind { WIFI, BATTERY, GEAR, BUG, BONE }

    private final Kind kind;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int color;
    private float level = 1f;
    private boolean charging;
    private BarStatus.Wifi wifi = BarStatus.Wifi.FULL;

    public BarGlyph(Context context, Kind kind, int color) {
        super(context);
        this.kind = kind;
        this.color = color;
    }

    public void setColor(int color) { this.color = color; invalidate(); }

    /** Battery fill, 0 to 1, and whether it is charging. */
    public void setBattery(float level, boolean charging) {
        this.level = Math.max(0f, Math.min(1f, level));
        this.charging = charging;
        invalidate();
    }

    /** Which Wi-Fi glyph to draw: arcs for the signal, a slash for no internet or off. */
    public void setWifi(BarStatus.Wifi wifi) {
        this.wifi = wifi;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float u = Math.min(getWidth(), getHeight()) / 24f;
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        paint.setColor(color);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2f * u);
        switch (kind) {
            case WIFI: {
                // three arcs and a dot, fanning up from a point below centre
                float baseY = cy + 7 * u;
                int arcs;
                switch (wifi) {
                    case LOW: arcs = 1; break;
                    case MID: arcs = 2; break;
                    case FULL: arcs = 3; break;
                    case NO_INTERNET: arcs = 3; break;
                    default: arcs = 0; break;
                }
                for (int i = 1; i <= arcs; i++) {
                    float r = i * 4.5f * u;
                    c.drawArc(new RectF(cx - r, baseY - r, cx + r, baseY + r), 225, 90, false, paint);
                }
                paint.setStyle(Paint.Style.FILL);
                c.drawCircle(cx, baseY, 1.4f * u, paint);
                if (wifi == BarStatus.Wifi.NO_INTERNET || wifi == BarStatus.Wifi.OFF) {
                    paint.setStyle(Paint.Style.STROKE);
                    c.drawLine(cx - 9 * u, cy - 9 * u, cx + 9 * u, cy + 9 * u, paint);
                }
                break;
            }
            case BATTERY: {
                RectF body = new RectF(cx - 9 * u, cy - 5 * u, cx + 7 * u, cy + 5 * u);
                c.drawRoundRect(body, 2.5f * u, 2.5f * u, paint);
                paint.setStyle(Paint.Style.FILL);
                c.drawRect(cx + 8 * u, cy - 2 * u, cx + 10 * u, cy + 2 * u, paint);
                float fill = (body.width() - 4 * u) * level;
                c.drawRoundRect(new RectF(body.left + 2 * u, body.top + 2 * u,
                        body.left + 2 * u + Math.max(fill, 0.5f * u), body.bottom - 2 * u), u, u, paint);
                if (charging) {   // a small bolt cut-out
                    paint.setColor(0xFF000000);
                    Path bolt = new Path();
                    bolt.moveTo(cx + 1 * u, cy - 4 * u);
                    bolt.lineTo(cx - 3 * u, cy + 1 * u);
                    bolt.lineTo(cx - 0.5f * u, cy + 1 * u);
                    bolt.lineTo(cx - 1 * u, cy + 4 * u);
                    bolt.lineTo(cx + 3 * u, cy - 1 * u);
                    bolt.lineTo(cx + 0.5f * u, cy - 1 * u);
                    bolt.close();
                    paint.setAlpha(110);
                    c.drawPath(bolt, paint);
                }
                break;
            }
            case GEAR: {
                c.drawCircle(cx, cy, 4 * u, paint);
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4;
                    c.drawLine(cx + (float) Math.cos(a) * 7 * u, cy + (float) Math.sin(a) * 7 * u,
                            cx + (float) Math.cos(a) * 9.5f * u, cy + (float) Math.sin(a) * 9.5f * u, paint);
                }
                break;
            }
            case BUG: {
                c.drawOval(new RectF(cx - 4.5f * u, cy - 4 * u, cx + 4.5f * u, cy + 8 * u), paint);
                c.drawCircle(cx, cy - 6 * u, 2.5f * u, paint);
                for (int s = -1; s <= 1; s += 2) {
                    for (int i = 0; i < 3; i++) {
                        float y = cy - 2 * u + i * 4 * u;
                        c.drawLine(cx + s * 4.5f * u, y, cx + s * 9 * u, y + (i - 1) * 1.5f * u, paint);
                    }
                }
                break;
            }
            case BONE: {
                c.drawLine(cx - 6 * u, cy + 6 * u, cx + 6 * u, cy - 6 * u, paint);
                paint.setStyle(Paint.Style.FILL);
                float[][] knobs = {{-7.5f, 4.5f}, {-4.5f, 7.5f}, {7.5f, -4.5f}, {4.5f, -7.5f}};
                for (float[] k : knobs) c.drawCircle(cx + k[0] * u, cy + k[1] * u, 2.2f * u, paint);
                break;
            }
        }
    }
}
