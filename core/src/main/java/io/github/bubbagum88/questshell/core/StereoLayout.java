package io.github.bubbagum88.questshell.core;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.View;
import android.view.ViewGroup;

public final class StereoLayout extends ViewGroup {
    private final View child;
    private Bitmap buffer;
    private Canvas bufferCanvas;

    public StereoLayout(Context context, View child) {
        super(context);
        this.child = child;
        setClipChildren(false);
        setClipToPadding(false);
        addView(child);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int h = MeasureSpec.getSize(heightMeasureSpec);
        child.measure(
                MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        child.layout(0, 0, r - l, b - t);
    }

    @Override
    public void onDescendantInvalidated(View child, View target) {
        super.onDescendantInvalidated(child, target);
        invalidate();
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        if (buffer == null || buffer.getWidth() != w || buffer.getHeight() != h) {
            if (buffer != null) buffer.recycle();
            buffer = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            bufferCanvas = new Canvas(buffer);
        }
        buffer.eraseColor(Color.TRANSPARENT);

        int halfH = h / 2;

        // Top half: left eye
        bufferCanvas.save();
        bufferCanvas.clipRect(0, 0, w, halfH);
        bufferCanvas.scale(1.0f, 0.5f);
        VrDepth.applyEye(-1);
        child.draw(bufferCanvas);
        bufferCanvas.restore();

        // Bottom half: right eye
        bufferCanvas.save();
        bufferCanvas.translate(0, halfH);
        bufferCanvas.clipRect(0, 0, w, h - halfH);
        bufferCanvas.scale(1.0f, 0.5f);
        VrDepth.applyEye(1);
        child.draw(bufferCanvas);
        bufferCanvas.restore();

        VrDepth.applyEye(0);
        canvas.drawBitmap(buffer, 0, 0, null);
    }

    @Override
    protected void onDetachedFromWindow() {
        if (buffer != null) {
            buffer.recycle();
            buffer = null;
            bufferCanvas = null;
        }
        super.onDetachedFromWindow();
    }
}
