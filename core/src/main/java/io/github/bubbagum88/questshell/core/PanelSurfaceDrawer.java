package io.github.bubbagum88.questshell.core;

import android.graphics.Canvas;
import android.graphics.Color;
import android.util.Log;
import android.view.Choreographer;
import android.view.Surface;
import android.view.View;
import android.view.ViewTreeObserver;

/**
 * Draws a view tree into a panel's #main surface. A panel service has no
 * window, so this is how every Betta panel shows anything; a panel activity
 * uses it too, since on the headset (0.16) VrShell showed #main empty while
 * the activity drew to its own display.
 *
 * <p>Draws on the main thread at the next frame after the view tree drew
 * (and once at the start), scaled to fit the surface. Logs the sizes once,
 * the first draw, failures, and a count every 500 frames.
 */
public final class PanelSurfaceDrawer implements Choreographer.FrameCallback,
        ViewTreeObserver.OnDrawListener {
    private static final String TAG = "Betta/PanelDraw";
    private static final int LOG_EVERY = 500;

    private final View view;
    private final Surface surface;
    private final int width;
    private final int height;
    private boolean dirty = true;
    private boolean posted;
    private boolean stopped;
    private long frames;
    private int failures;

    public PanelSurfaceDrawer(View view, Surface surface, int width, int height) {
        this.view = view;
        this.surface = surface;
        this.width = width;
        this.height = height;
    }

    public void start() {
        Log.i(TAG, "drawing view " + view.getWidth() + "x" + view.getHeight()
                + " (display " + view.getDisplay() + ") into #main " + width + "x" + height);
        view.getViewTreeObserver().addOnDrawListener(this);
        post();
    }

    public void stop() {
        stopped = true;
        if (view.getViewTreeObserver().isAlive()) {
            view.getViewTreeObserver().removeOnDrawListener(this);
        }
        Choreographer.getInstance().removeFrameCallback(this);
        Log.i(TAG, "stopped after " + frames + " frames, " + failures + " failures");
    }

    @Override
    public void onDraw() {
        dirty = true;
        post();
    }

    private void post() {
        if (stopped || posted) return;
        posted = true;
        Choreographer.getInstance().postFrameCallback(this);
    }

    @Override
    public void doFrame(long frameTimeNanos) {
        posted = false;
        if (stopped || !dirty || !surface.isValid()) return;
        if (view.getWidth() == 0 || view.getHeight() == 0) return; // not laid out yet: wait for onDraw
        dirty = false;
        Canvas canvas;
        try {
            canvas = surface.lockHardwareCanvas();
        } catch (RuntimeException e) {
            if (failures++ < 5) Log.w(TAG, "can't lock #main", e);
            return;
        }
        try {
            canvas.drawColor(Color.BLACK);
            int w = view.getWidth();
            int h = view.getHeight();
            if (w > 0 && h > 0 && width > 0 && height > 0) {
                canvas.scale((float) width / w, (float) height / h);
            }
            view.draw(canvas);
        } finally {
            surface.unlockCanvasAndPost(canvas);
        }
        frames++;
        if (frames == 1 || frames % LOG_EVERY == 0) {
            Log.i(TAG, "frame " + frames + " drawn (view " + view.getWidth() + "x" + view.getHeight() + ")");
        }
    }
}
