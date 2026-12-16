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

    public static View logicalRoot(View view) {
        for (android.view.ViewParent parent = view.getParent(); parent != null; parent = parent.getParent()) {
            if (parent instanceof StereoLayout && ((StereoLayout) parent).getChildCount() > 0) {
                return ((StereoLayout) parent).getChildAt(0);
            }
        }
        return view.getRootView();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = MeasureSpec.getSize(heightMeasureSpec);
        child.measure(
                MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        child.layout(0, 0, right - left, bottom - top);
    }

    @Override
    public void onDescendantInvalidated(View child, View target) {
        super.onDescendantInvalidated(child, target);
        invalidate();
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) return;

        if (buffer == null || buffer.getWidth() != width || buffer.getHeight() != height) {
            if (buffer != null) buffer.recycle();
            buffer = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            bufferCanvas = new Canvas(buffer);
        }
        buffer.eraseColor(Color.TRANSPARENT);

        int halfHeight = height / 2;

        try {
            // Top half: left eye
            bufferCanvas.save();
            bufferCanvas.clipRect(0, 0, width, halfHeight);
            bufferCanvas.scale(1.0f, 0.5f);
            VrDepth.applyEye(-1);
            child.draw(bufferCanvas);
            bufferCanvas.restore();

            // Bottom half: right eye
            bufferCanvas.save();
            bufferCanvas.translate(0, halfHeight);
            bufferCanvas.clipRect(0, 0, width, height - halfHeight);
            bufferCanvas.scale(1.0f, 0.5f);
            VrDepth.applyEye(1);
            child.draw(bufferCanvas);
            bufferCanvas.restore();
        } finally {
            VrDepth.applyEye(0);
        }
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
