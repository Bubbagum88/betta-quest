package io.github.bubbagum88.questshell;

import android.content.Context;
import android.content.Intent;
import android.hardware.display.DisplayManager;
import android.os.Bundle;
import android.util.Log;
import android.view.Display;
import android.view.Surface;
import android.view.View;

import io.github.bubbagum88.questshell.core.PanelEnvironment;
import io.github.bubbagum88.questshell.core.PanelLink;
import io.github.bubbagum88.questshell.core.PanelSurfaceDrawer;

/**
 * Betta as a VrShell panel instead of a 2D window (plan step 2, spec 11).
 * The same screen as {@link MainActivity}; the manifest marks it as a
 * {@code reprojected} panel activity, so Android draws it into VrShell's
 * surface; on the headset (0.16) #main stayed an empty frame. 0.17 drew the
 * screen into #main itself and crashed: the window's own renderer then could
 * not connect to that surface ("already connected to another API"), which
 * suggests the window's display IS backed by #main.
 *
 * <p>0.18 is a diagnostic: it logs which display the window is on (id, name,
 * size, state, flags), the window's size and when it draws, and display
 * changes (tag Betta/PanelWin). Drawing into #main ourselves is off unless
 * {@code debug.betta.panel_draw} is 1, and then waits until the window has
 * been laid out. Opened with {@code am start -n
 * io.github.bubbagum88.betta/io.github.bubbagum88.questshell.PanelActivity};
 * any startActivity of it becomes a panel launch (spec 11). Experimental:
 * not tried on a headset.
 */
public class PanelActivity extends MainActivity implements PanelLink.Listener,
        DisplayManager.DisplayListener {
    private static final String TAG = "Betta/PanelWin";
    private static final String DRAW_PROP = "debug.betta.panel_draw";

    private PanelLink link;
    private PanelSurfaceDrawer drawer;
    private DisplayManager displays;
    private int windowDraws;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        displays = (DisplayManager) getSystemService(Context.DISPLAY_SERVICE);
        displays.registerDisplayListener(this, null);
        View decor = getWindow().getDecorView();
        decor.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) ->
                Log.i(TAG, "window laid out " + (r - l) + "x" + (b - t) + " on " + describe(v.getDisplay())));
        decor.getViewTreeObserver().addOnDrawListener(() -> {
            windowDraws++;
            if (windowDraws <= 3 || windowDraws % 500 == 0) {
                Log.i(TAG, "window draw " + windowDraws + " (" + decor.getWidth() + "x" + decor.getHeight() + ")");
            }
        });
        Log.i(TAG, "created on " + describe(getDisplay()) + ", " + DRAW_PROP + "=" + drawMode());
        link = new PanelLink(this);
        link.setListener(this);
        link.connect(getIntent());
    }

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        Log.i(TAG, "attached on " + describe(getWindow().getDecorView().getDisplay()));
    }

    @Override
    public void onDisplayAdded(int id) {
        Log.i(TAG, "display added " + describe(displays.getDisplay(id)));
    }

    @Override
    public void onDisplayChanged(int id) {
        Display current = getWindow().getDecorView().getDisplay();
        if (current != null && current.getDisplayId() == id) {
            Log.i(TAG, "our display changed " + describe(current));
        }
    }

    @Override
    public void onDisplayRemoved(int id) {
        Log.i(TAG, "display removed " + id);
    }

    private static String describe(Display display) {
        if (display == null) return "no display";
        android.graphics.Point size = new android.graphics.Point();
        display.getRealSize(size);
        return "display " + display.getDisplayId() + " '" + display.getName() + "' " + size.x + "x" + size.y
                + " state " + display.getState() + " flags 0x" + Integer.toHexString(display.getFlags());
    }

    private static String drawMode() {
        try {
            Object value = Class.forName("android.os.SystemProperties")
                    .getMethod("get", String.class, String.class)
                    .invoke(null, DRAW_PROP, "0");
            return String.valueOf(value);
        } catch (ReflectiveOperationException e) {
            return "0";
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (PanelLink.isPanelLaunch(intent)) {
            stopDrawing();
            link.close();
            link.connect(intent);
        }
    }

    @Override
    public void onMainSurface(Surface surface, PanelEnvironment environment) {
        stopDrawing();
        Log.i(TAG, "#main surface arrived; window " + getWindow().getDecorView().getWidth() + "x"
                + getWindow().getDecorView().getHeight() + " on " + describe(getWindow().getDecorView().getDisplay()));
        if (!"1".equals(drawMode())) {
            Log.i(TAG, "not drawing into #main (" + DRAW_PROP + " is not 1)");
            return;
        }
        int width = environment == null ? 0 : environment.widthPx;
        int height = environment == null ? 0 : environment.heightPx;
        drawer = new PanelSurfaceDrawer(getWindow().getDecorView(), surface, width, height);
        drawer.start();
    }

    private void stopDrawing() {
        if (drawer != null) {
            drawer.stop();
            drawer = null;
        }
    }

    @Override
    protected void onDestroy() {
        displays.unregisterDisplayListener(this);
        stopDrawing();
        link.close();
        super.onDestroy();
    }
}
