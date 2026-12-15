package io.github.bubbagum88.questshell.core;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/**
 * Betta's own simple line glyph for each system surface, drawn with Canvas
 * (no image files, so they take any theme colour and any size).
 */
final class SlotGlyph extends View {
    private final Slot slot;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int color;

    SlotGlyph(Context context, Slot slot, int color) {
        super(context);
        this.slot = slot;
        setColor(color);
    }

    void setColor(int color) {
        this.color = color;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), u = Math.min(w, h) / 24f;
        float cx = w / 2f, cy = h / 2f;
        paint.setColor(color);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2f * u);
        paint.setStrokeCap(Paint.Cap.ROUND);
        switch (slot) {
            case QUICK_SETTINGS:      // two sliders
                for (int i = 0; i < 2; i++) {
                    float y = cy + (i == 0 ? -5 : 5) * u;
                    c.drawLine(cx - 8 * u, y, cx + 8 * u, y, paint);
                    paint.setStyle(Paint.Style.FILL);
                    c.drawCircle(cx + (i == 0 ? 3 : -3) * u, y, 3 * u, paint);
                    paint.setStyle(Paint.Style.STROKE);
                }
                break;
            case SETTINGS:            // a ring with four ticks
                c.drawCircle(cx, cy, 4 * u, paint);
                for (int i = 0; i < 4; i++) {
                    double a = i * Math.PI / 2 + Math.PI / 4;
                    c.drawLine(cx + (float) Math.cos(a) * 7 * u, cy + (float) Math.sin(a) * 7 * u,
                            cx + (float) Math.cos(a) * 9.5f * u, cy + (float) Math.sin(a) * 9.5f * u, paint);
                }
                break;
            case NOTIFICATIONS:       // a bell-like dome and a clapper
                c.drawArc(new RectF(cx - 7 * u, cy - 9 * u, cx + 7 * u, cy + 5 * u), 180, 180, false, paint);
                c.drawLine(cx - 7 * u, cy - 2 * u, cx - 7 * u, cy + 5 * u, paint);
                c.drawLine(cx + 7 * u, cy - 2 * u, cx + 7 * u, cy + 5 * u, paint);
                c.drawLine(cx - 9 * u, cy + 5 * u, cx + 9 * u, cy + 5 * u, paint);
                c.drawCircle(cx, cy + 9 * u, 1.5f * u, paint);
                break;
            case PROFILE:             // head and shoulders
                c.drawCircle(cx, cy - 4 * u, 4 * u, paint);
                c.drawArc(new RectF(cx - 8 * u, cy + 2 * u, cx + 8 * u, cy + 16 * u), 180, 180, false, paint);
                break;
            case LIBRARY:             // a 2 x 2 grid
                for (int i = 0; i < 2; i++) for (int j = 0; j < 2; j++) {
                    float x = cx + (i == 0 ? -8 : 1) * u, y = cy + (j == 0 ? -8 : 1) * u;
                    c.drawRoundRect(new RectF(x, y, x + 7 * u, y + 7 * u), 2 * u, 2 * u, paint);
                }
                break;
            case BAR:                 // a pill with three dots
                c.drawRoundRect(new RectF(cx - 10 * u, cy - 4 * u, cx + 10 * u, cy + 4 * u), 4 * u, 4 * u, paint);
                paint.setStyle(Paint.Style.FILL);
                for (int i = -1; i <= 1; i++) c.drawCircle(cx + i * 5 * u, cy, 1.4f * u, paint);
                break;
            default:                  // content: a card
                c.drawRoundRect(new RectF(cx - 8 * u, cy - 7 * u, cx + 8 * u, cy + 7 * u), 3 * u, 3 * u, paint);
                c.drawLine(cx - 4 * u, cy - 2 * u, cx + 4 * u, cy - 2 * u, paint);
                c.drawLine(cx - 4 * u, cy + 2 * u, cx + 1 * u, cy + 2 * u, paint);
        }
    }
}
