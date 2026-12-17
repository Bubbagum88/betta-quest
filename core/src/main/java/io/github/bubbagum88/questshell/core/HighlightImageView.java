package io.github.bubbagum88.questshell.core;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.util.AttributeSet;
import android.widget.ImageView;

public class HighlightImageView extends ImageView {
    private final int hoverColor;
    private final int pressedColor;
    private final float maxRadiusPx;
    private final Paint maskPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private RectF imageBounds;

    public HighlightImageView(Context context, AttributeSet attrs) {
        super(context, attrs);
        hoverColor = context.getColor(R.color.vr_tile_hover);
        pressedColor = context.getColor(R.color.vr_tile_pressed);
        maxRadiusPx = 12f * context.getResources().getDisplayMetrics().density;
        maskPaint.setColor(Color.BLACK);
        maskPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
    }

    @Override
    public void setImageDrawable(Drawable drawable) {
        imageBounds = null;
        super.setImageDrawable(drawable);
    }

    @Override
    public void setImageResource(int resId) {
        imageBounds = null;
        super.setImageResource(resId);
    }

    @Override
    public void setImageBitmap(Bitmap bm) {
        imageBounds = null;
        super.setImageBitmap(bm);
    }

    @Override
    public void setImageURI(Uri uri) {
        imageBounds = null;
        super.setImageURI(uri);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        imageBounds = null;
        super.onSizeChanged(w, h, oldw, oldh);
    }

    @Override
    protected void drawableStateChanged() {
        super.drawableStateChanged();
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) {
            super.onDraw(canvas);
            return;
        }
        boolean round = getBackground() == null && getDrawable() != null;
        int overlay = isPressed() ? pressedColor
                : (isHovered() || isFocused()) ? hoverColor : 0;

        if (!round && overlay == 0) {
            super.onDraw(canvas);
            return;
        }

        int save = canvas.saveLayer(0, 0, w, h, null);
        super.onDraw(canvas);
        if (overlay != 0) {
            canvas.drawColor(overlay, PorterDuff.Mode.SRC_ATOP);
        }
        if (round) {
            if (imageBounds == null) imageBounds = measureOpaqueBounds(w, h);
            float r = Math.min(maxRadiusPx, Math.min(imageBounds.width(), imageBounds.height()) * 0.25f);
            canvas.drawRoundRect(imageBounds, r, r, maskPaint);
        }
        canvas.restoreToCount(save);
    }

    private RectF measureOpaqueBounds(int w, int h) {
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        super.onDraw(new Canvas(bmp));
        int[] px = new int[w * h];
        bmp.getPixels(px, 0, w, 0, 0, w, h);
        bmp.recycle();

        int minX = w, minY = h, maxX = -1, maxY = -1;
        for (int y = 0; y < h; y++) {
            int row = y * w;
            for (int x = 0; x < w; x++) {
                if ((px[row + x] >>> 24) > 16) {
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                }
            }
        }
        if (maxX < minX || maxY < minY) return new RectF(0, 0, w, h);
        return new RectF(minX, minY, maxX + 1, maxY + 1);
    }
}
