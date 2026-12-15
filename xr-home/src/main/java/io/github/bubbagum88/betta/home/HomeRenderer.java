package io.github.bubbagum88.betta.home;

import android.app.Activity;
import android.content.Intent;
import android.graphics.SurfaceTexture;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Surface;

import io.github.bubbagum88.questshell.core.PanelGeometry;

import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * The render thread. It owns the GL context (made in native code), so each
 * panel's SurfaceTexture is created and updated here. Panel 0 is Betta's own
 * screen, in a Presentation on a VirtualDisplay this app owns. The others are
 * app windows: another app's activity on its own VirtualDisplay, launched and
 * driven through {@link RootClient} (step 3 of the VrShell rewrite plan).
 */
public final class HomeRenderer extends Thread {
    static final String TAG = "BettaHome";
    static final int MAIN_W = 1280, MAIN_H = 800, DPI = 160;
    static final int APP_W = 1024, APP_H = 640;
    /** VIRTUAL_DISPLAY_FLAG_DESTROY_CONTENT_ON_REMOVAL (hidden): close the app with its window. */
    private static final int FLAG_DESTROY_CONTENT_ON_REMOVAL = 1 << 8;

    /** Metres from the user to Betta's screen, the keyboard and app windows. */
    static final float MAIN_DIST = 1.8f, KEYBOARD_DIST = 1.5f, APP_DIST = 1.9f;
    /** Gap between neighbouring windows, degrees. */
    static final float GAP_DEG = 4f;

    static { System.loadLibrary("bettahome"); }

    /** Pixels per degree (spec 47): ro.ovr.displaydensity, else 16. Read once. */
    static final int PPD = PanelGeometry.ppdFromProperty(systemProperty("ro.ovr.displaydensity"));

    private static String systemProperty(String key) {
        try {
            Class<?> c = Class.forName("android.os.SystemProperties");
            return (String) c.getMethod("get", String.class).invoke(null, key);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;   // hidden API refused: the default applies
        }
    }

    /** Size in metres of a window of widthPx at distance: it covers widthPx / PPD degrees. */
    static float widthM(int widthPx, float distanceM) {
        return PanelGeometry.flatWidthM(widthPx, PPD, distanceM);
    }

    static native long nativeCreate(Activity activity);
    static native int nativeAddPanel(long handle, int widthPx, int heightPx, float widthM,
                                     float x, float y, float z, float yaw);
    static native int nativePanelTexture(long handle, int index);
    static native void nativeRemovePanel(long handle, int index);
    static native int nativeMaxPanels();
    static native boolean nativeFrame(long handle, float[] stMatrices, float[] out);
    static native void nativeRequestExit(long handle);
    static native void nativeDestroy(long handle);

    /** One panel: a surface the native side copies into a quad layer. */
    private static final class Panel {
        int index;
        int width, height;
        SurfaceTexture texture;
        Surface surface;
        VirtualDisplay display;
        PanelPresentation presentation;   // Betta's screen only
        Keyboard keyboard;                // the keyboard panel only
        String app;                       // app windows: the component shown
    }

    private final Activity activity;
    private final PanelContent.Factory content;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ConcurrentLinkedQueue<Runnable> glTasks = new ConcurrentLinkedQueue<>();
    private final RootClient root;
    private volatile Runnable onSetupFailed;
    private volatile boolean stopping;
    private volatile long handle;
    private Panel[] panels;
    /** Render thread only. */
    private Panel keyboardPanel;
    /** The app window last pointed into: where the Keyboard button types. */
    private volatile Panel lastApp;
    /** Render thread only: app windows opened so far, and each side's outer edge in degrees. */
    private int appCount;
    private final float[] edgeDeg = new float[2];

    public HomeRenderer(Activity activity, PanelContent.Factory content) {
        super("BettaHomeRender");
        this.activity = activity;
        this.content = content;
        this.root = new RootClient(activity);
    }

    /** Ends the session and waits (up to 3 s) for the thread to finish. */
    public void stopAndJoin() {
        stopping = true;
        try { join(3000); } catch (InterruptedException ignored) { }
    }

    /**
     * Opens an app in a window inside Home. Main thread. Returns false when
     * Home can't (no root, no free panel); the caller then opens it the usual
     * way, as a VrShell window.
     */
    boolean openAppWindow(Intent intent) {
        if (intent.getComponent() == null || handle == 0) return false;
        if (isVrApp(intent.getComponent().getPackageName())) return false;  // it takes the view itself
        if (!root.ensureStarted()) return false;
        String component = intent.getComponent().flattenToShortString();
        glTasks.add(() -> {
            // App windows go outwards from Betta's screen, side by side with a
            // gap: right, left, further right... (spec 47 section 2). The edge
            // of each side is the angle where the next window starts.
            boolean any = false;
            for (Panel q : panels) if (q != null && q.app != null) any = true;
            if (!any) { appCount = 0; edgeDeg[0] = edgeDeg[1] = 0f; }
            int side = (appCount++ % 2 == 0) ? -1 : 1;
            float widthDeg = PanelGeometry.degrees(APP_W, PPD);
            if (edgeDeg[0] == 0f) { edgeDeg[0] = edgeDeg[1] = PanelGeometry.degrees(MAIN_W, PPD) / 2f; }
            int s = side < 0 ? 0 : 1;
            float centreDeg = edgeDeg[s] + GAP_DEG + widthDeg / 2f;
            edgeDeg[s] = centreDeg + widthDeg / 2f;
            float yaw = side * (float) Math.toRadians(centreDeg);
            float r = APP_DIST;
            Panel p = addPanel(APP_W, APP_H, widthM(APP_W, r), (float) (-Math.sin(yaw) * r), 1.4f,
                    (float) (-Math.cos(yaw) * r), yaw);
            if (p == null) {
                main.post(() -> activity.startActivity(intent));
                return;
            }
            p.app = component;
            DisplayManager dm = activity.getSystemService(DisplayManager.class);
            p.display = dm.createVirtualDisplay("BettaHomeApp" + p.index, APP_W, APP_H, DPI,
                    p.surface, FLAG_DESTROY_CONTENT_ON_REMOVAL);
            int displayId = p.display.getDisplay().getDisplayId();
            Log.i(TAG, "app window " + p.index + " on display " + displayId + ": " + component);
            root.launch(displayId, component, ok -> {
                if (!ok) {
                    Log.w(TAG, "root launch failed; opening as a VrShell window instead");
                    glTasks.add(() -> closePanel(p));
                    main.post(() -> activity.startActivity(intent));
                }
            });
        });
        return true;
    }

    /**
     * Shows the keyboard panel under Betta's screen, typing into sink; if it
     * is already up, it types into sink from now on. Main thread.
     */
    void openKeyboard(Keyboard.Sink sink) {
        glTasks.add(() -> {
            if (handle == 0) return;
            Panel k = keyboardPanel;
            if (k == null) {
                k = addPanel(Keyboard.W, Keyboard.H, widthM(Keyboard.W, KEYBOARD_DIST), 0, 0.62f, -KEYBOARD_DIST, 0);
                if (k == null) { Log.w(TAG, "no free panel for the keyboard"); return; }
                keyboardPanel = k;
                DisplayManager dm = activity.getSystemService(DisplayManager.class);
                k.display = dm.createVirtualDisplay("BettaHomeKeyboard", Keyboard.W, Keyboard.H, DPI, k.surface, 0);
            }
            Panel shown = k;
            main.post(() -> {
                if (shown.keyboard == null) {
                    shown.keyboard = new Keyboard(activity, shown.display.getDisplay());
                    shown.keyboard.show();
                }
                shown.keyboard.setSink(sink);
            });
        });
    }

    /** Hides the keyboard panel. Main thread. */
    void closeKeyboard() {
        glTasks.add(() -> {
            Panel k = keyboardPanel;
            keyboardPanel = null;
            if (k != null) closePanel(k);
        });
    }

    /** The keyboard, typing into the app window last pointed into. Main thread. */
    void openKeyboardForApp() {
        Panel p = lastApp;
        if (p == null || p.display == null) { Log.i(TAG, "keyboard: no app window to type into"); return; }
        int display = p.display.getDisplay().getDisplayId();
        openKeyboard(new Keyboard.Sink() {
            @Override public void text(String text) { root.text(display, text); }
            @Override public void command(String name) {
                switch (name) {
                    case "BACKSPACE": root.key(display, KeyEvent.KEYCODE_DEL); break;
                    case "ACTION_KEY": root.key(display, KeyEvent.KEYCODE_ENTER); break;
                    case "DISMISS": closeKeyboard(); break;
                }
            }
        });
    }

    private boolean isVrApp(String pkg) {
        Intent vr = new Intent(Intent.ACTION_MAIN).addCategory("com.oculus.intent.category.VR").setPackage(pkg);
        return !activity.getPackageManager().queryIntentActivities(vr, 0).isEmpty();
    }

    private Panel addPanel(int w, int h, float widthM, float x, float y, float z, float yaw) {
        int index = nativeAddPanel(handle, w, h, widthM, x, y, z, yaw);
        if (index < 0) return null;
        Panel p = new Panel();
        p.index = index;
        p.width = w;
        p.height = h;
        p.texture = new SurfaceTexture(nativePanelTexture(handle, index));
        p.texture.setDefaultBufferSize(w, h);
        p.surface = new Surface(p.texture);
        panels[index] = p;
        return p;
    }

    private void closePanel(Panel p) {
        panels[p.index] = null;
        if (lastApp == p) lastApp = null;
        nativeRemovePanel(handle, p.index);
        VirtualDisplay display = p.display;
        main.post(() -> {
            if (p.presentation != null) {
                p.presentation.dismiss();
                p.presentation.destroyContent();
            }
            if (p.keyboard != null) p.keyboard.dismiss();
            if (display != null) display.release();
            p.surface.release();
        });
        p.texture.release();
    }

    /**
     * What to do when Home can't start (no OpenXR runtime, no panel): by
     * default it closes; as the HOME app it should show a flat screen
     * instead, so the headset never ends up without a launcher.
     */
    public void setOnSetupFailed(Runnable r) { onSetupFailed = r; }

    private Runnable failure() {
        Runnable r = onSetupFailed;
        return () -> {
            if (r != null) r.run();
            activity.finish();
        };
    }

    @Override public void run() {
        handle = nativeCreate(activity);
        if (handle == 0) {
            Log.e(TAG, "OpenXR setup failed; see the lines above");
            main.post(failure());
            return;
        }
        int max = nativeMaxPanels();
        panels = new Panel[max];
        Panel home = addPanel(MAIN_W, MAIN_H, widthM(MAIN_W, MAIN_DIST), 0, 1.4f, -MAIN_DIST, 0);
        Log.i(TAG, "panel model: " + PPD + " px per degree, Betta's screen " + PanelGeometry.degrees(MAIN_W, PPD) + " degrees wide");
        if (home == null) {
            Log.e(TAG, "no panel for Betta's screen");
            nativeDestroy(handle);
            handle = 0;
            main.post(failure());
            return;
        }
        DisplayManager dm = activity.getSystemService(DisplayManager.class);
        // Flags 0: a private display that shows only this app's own windows.
        home.display = dm.createVirtualDisplay("BettaHomePanel", MAIN_W, MAIN_H, DPI, home.surface, 0);
        main.post(() -> {
            home.presentation = new PanelPresentation(activity, home.display.getDisplay(), content,
                    () -> { if (handle != 0) nativeRequestExit(handle); }, this::openAppWindow,
                    new PanelPresentation.Keyboards() {
                        @Override public void open(Keyboard.Sink sink) { openKeyboard(sink); }
                        @Override public void close() { closeKeyboard(); }
                        @Override public void openForApp() { openKeyboardForApp(); }
                    });
            home.presentation.show();
        });

        float[] st = new float[16 * max];
        float[] identity = new float[16];
        android.opengl.Matrix.setIdentityM(identity, 0);
        float[] out = new float[5];
        int downPanel = -1;
        long downTime = 0;
        boolean exitAsked = false;
        while (true) {
            Runnable task;
            while ((task = glTasks.poll()) != null) task.run();
            if (stopping && !exitAsked) { nativeRequestExit(handle); exitAsked = true; }
            for (int i = 0; i < max; i++) {
                Panel p = panels[i];
                if (p == null) { System.arraycopy(identity, 0, st, 16 * i, 16); continue; }
                p.texture.updateTexImage();
                float[] m = new float[16];
                p.texture.getTransformMatrix(m);
                System.arraycopy(m, 0, st, 16 * i, 16);
            }
            if (!nativeFrame(handle, st, out)) break;

            int hit = (int) out[0];
            boolean down = hit >= 0 && out[3] > 0.5f;
            if (downPanel >= 0 && panels[downPanel] == null) downPanel = -1;  // closed while held
            // A press stays with the panel it started on.
            int target = downPanel >= 0 ? downPanel : hit;
            Panel p = target >= 0 ? panels[target] : null;
            if (p != null) {
                float x = out[1] * p.width, y = out[2] * p.height;
                int action = -1;
                if (down && downPanel < 0) {
                    action = MotionEvent.ACTION_DOWN;
                    downTime = SystemClock.uptimeMillis();
                    downPanel = target;
                } else if (down && hit == downPanel) {
                    action = MotionEvent.ACTION_MOVE;
                } else if (downPanel >= 0) {
                    action = hit == downPanel ? MotionEvent.ACTION_UP : MotionEvent.ACTION_CANCEL;
                    downPanel = -1;
                }
                if (action >= 0) touch(p, action, x, y, downTime);
            }
            if (out[4] > 0.5f && hit >= 0 && panels[hit] != null) back(panels[hit]);
            if (stopping && exitAsked) SystemClock.sleep(1);
        }
        for (Panel p : panels) if (p != null) closePanel(p);
        root.close();
        main.post(activity::finish);
        nativeDestroy(handle);
        handle = 0;
    }

    private void touch(Panel p, int action, float x, float y, long downTime) {
        if (p.app != null) {
            lastApp = p;
            root.touch(p.display.getDisplay().getDisplayId(), action, x, y, downTime);
            return;
        }
        MotionEvent ev = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, y, 0);
        main.post(() -> {
            if (p.presentation != null) p.presentation.dispatchTouch(ev);
            else if (p.keyboard != null) p.keyboard.dispatchTouch(ev);
            ev.recycle();
        });
    }

    /** B / Y on a panel: Back in an app window, nothing on Betta's screen yet. */
    private void back(Panel p) {
        if (p.app != null) root.key(p.display.getDisplay().getDisplayId(), KeyEvent.KEYCODE_BACK);
    }
}
