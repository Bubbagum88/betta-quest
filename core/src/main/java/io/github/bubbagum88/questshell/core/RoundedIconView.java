package io.github.bubbagum88.questshell.core;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.util.AttributeSet;
import android.widget.ImageView;

/** ImageView that clips its background, image, and foreground to rounded corners even in software rendering. */
public class RoundedIconView extends ImageView {
    private final Paint maskPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float radiusPx;

    public RoundedIconView(Context context) {
        this(context, null);
    }

    public RoundedIconView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public RoundedIconView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        radiusPx = 10f * context.getResources().getDisplayMetrics().density;
        maskPaint.setColor(Color.BLACK);
        maskPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
    }

    @Override
    public void draw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) {
            super.draw(canvas);
            return;
        }
        int save = canvas.saveLayer(0, 0, w, h, null);
        super.draw(canvas);
        canvas.drawRoundRect(0, 0, w, h, radiusPx, radiusPx, maskPaint);
        canvas.restoreToCount(save);
    }
}
