package io.github.bubbagum88.betta.home;

import android.app.Activity;
import android.graphics.SurfaceTexture;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.MotionEvent;
import android.view.Surface;

/**
 * The render thread. It owns the GL context (made in native code), so the
 * SurfaceTexture that receives the panel's pixels is created and updated
 * here. The panel's views live on the main thread, in a Presentation on a
 * VirtualDisplay this app owns; pointer input is posted to them as touches.
 */
public final class HomeRenderer extends Thread {
    static final String TAG = "BettaHome";
    // Same numbers as PANEL_W / PANEL_H in home.c.
    static final int PANEL_W = 1280, PANEL_H = 800, PANEL_DPI = 160;

    static { System.loadLibrary("bettahome"); }

    static native long nativeCreate(Activity activity);
    static native int nativeTexture(long handle);
    static native boolean nativeFrame(long handle, float[] stMatrix, float[] out);
    static native void nativeRequestExit(long handle);
    static native void nativeDestroy(long handle);

    private final Activity activity;
    private final PanelContent.Factory content;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile boolean stopping;
    private volatile long handle;

    public HomeRenderer(Activity activity, PanelContent.Factory content) {
        super("BettaHomeRender");
        this.activity = activity;
        this.content = content;
    }

    /** Ends the session and waits (up to 3 s) for the thread to finish. */
    public void stopAndJoin() {
        stopping = true;
        try { join(3000); } catch (InterruptedException ignored) { }
    }

    @Override public void run() {
        handle = nativeCreate(activity);
        if (handle == 0) {
            Log.e(TAG, "OpenXR setup failed; see the lines above");
            main.post(activity::finish);
            return;
        }
        SurfaceTexture texture = new SurfaceTexture(nativeTexture(handle));
        texture.setDefaultBufferSize(PANEL_W, PANEL_H);
        Surface surface = new Surface(texture);
        DisplayManager dm = activity.getSystemService(DisplayManager.class);
        // Flags 0: a private display that shows only this app's own windows.
        VirtualDisplay display = dm.createVirtualDisplay("BettaHomePanel", PANEL_W, PANEL_H,
                PANEL_DPI, surface, 0);
        PanelPresentation[] panel = new PanelPresentation[1];
        main.post(() -> {
            panel[0] = new PanelPresentation(activity, display.getDisplay(), content, () -> {
                if (handle != 0) nativeRequestExit(handle);
            });
            panel[0].show();
        });

        float[] st = new float[16];
        float[] out = new float[4];
        boolean wasDown = false;
        long downTime = 0;
        boolean exitAsked = false;
        while (true) {
            if (stopping && !exitAsked) { nativeRequestExit(handle); exitAsked = true; }
            texture.updateTexImage();
            texture.getTransformMatrix(st);
            if (!nativeFrame(handle, st, out)) break;
            boolean hit = out[0] > 0.5f, down = hit && out[3] > 0.5f;
            float x = out[1] * PANEL_W, y = out[2] * PANEL_H;
            int action = -1;
            if (down && !wasDown) { action = MotionEvent.ACTION_DOWN; downTime = SystemClock.uptimeMillis(); }
            else if (down) action = MotionEvent.ACTION_MOVE;
            else if (wasDown) action = hit ? MotionEvent.ACTION_UP : MotionEvent.ACTION_CANCEL;
            wasDown = down;
            if (action >= 0) {
                MotionEvent ev = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, y, 0);
                main.post(() -> {
                    if (panel[0] != null) panel[0].dispatchTouch(ev);
                    ev.recycle();
                });
            }
            if (stopping && exitAsked) {
                // The runtime ends the session through events; nativeFrame
                // returns false when it has.
                SystemClock.sleep(1);
            }
        }
        main.post(() -> {
            if (panel[0] != null) {
                panel[0].dismiss();
                panel[0].destroyContent();
            }
            display.release();
            surface.release();
            activity.finish();
        });
        texture.release();
        nativeDestroy(handle);
        handle = 0;
    }
}
