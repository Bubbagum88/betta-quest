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
    /** The main panel's size in pixels: Betta's screen, 1280 x 800 unless the host asks for stock's. */
    private volatile int mainW = MAIN_W, mainH = MAIN_H;

    /**
     * The main panel's size (before {@link #start}). Stock's Library is 800 x 500
     * (spec 17 capture: "resizes #main to 800x500").
     */
    public void setMainSize(int w, int h) { mainW = w; mainH = h; }

    /** The name on the main panel's control bar ("Betta" unless the host names its screen, e.g. "Library"). */
    private volatile String mainTitle = "Betta";
    public void setMainTitle(String title) { mainTitle = title; }
    /** VIRTUAL_DISPLAY_FLAG_DESTROY_CONTENT_ON_REMOVAL (hidden): close the app with its window. */
    private static final int FLAG_DESTROY_CONTENT_ON_REMOVAL = 1 << 8;

    /** Metres from the user to Betta's screen, the keyboard and app windows. */
    static final float MAIN_DIST = 1.8f, KEYBOARD_DIST = 1.5f, APP_DIST = 1.9f;
    /** Gap between neighbouring windows, degrees. */
    static final float GAP_DEG = 4f;

    static { System.loadLibrary("bettahome"); }

    /** Pixels per degree (spec 47): ro.ovr.displaydensity, else 16. Read once. */
    static final int PPD = PanelGeometry.ppdFromProperty(systemProperty("ro.ovr.displaydensity"));

    /**
     * Supersample of Betta's own screen (1 to 3, default 1): its surface has SS times the
     * pixels and SS times the density, so it looks the same size and draws text from more
     * pixels. For comparing sharpness on a headset: adb shell setprop persist.betta.home.ss 2,
     * then restart Home. Windows of other apps and the keyboard are not scaled (their control
     * bars are in pixels).
     */
    static final int SS = PanelGeometry.ssFromProperty(systemProperty("persist.betta.home.ss"));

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

    /** Intent extra: run as an overlay session over the running app (spec 42). */
    public static final String EXTRA_OVERLAY = "io.github.bubbagum88.betta.OVERLAY";

    static native long nativeCreate(Activity activity, boolean overlay);
    static native int nativeAddPanel(long handle, int widthPx, int heightPx, float widthM,
                                     float x, float y, float z, float yaw);
    static native int nativePanelTexture(long handle, int index);
    static native void nativeRemovePanel(long handle, int index);
    static native void nativeBeginDrag(long handle, int win, int bar, boolean resize, int side,
                                       float scaleLo, float scaleHi, float widthDeg0);
    static native void nativeEndDrag(long handle, float[] out);
    static native void nativeSetPanelPose(long handle, int index, float widthM, float x, float y,
                                          float z, float yaw);
    static native void nativeSetPanelHidden(long handle, int index, boolean hidden);
    static native void nativeSetPanelCorners(long handle, int index, float top, float bottom);
    static native void nativeSetPanelHandles(long handle, int index, float zone);
    static native void nativeSetPanelPitch(long handle, int index, float pitch, float yaw);
    static native void nativeSetPanelPassive(long handle, int index, boolean passive);
    static native void nativeSetBarGap(long handle, int index, float gap);
    static native void nativeSetRecenterRing(long handle, float hold, boolean done);

    /** Stock's corner radius in panel pixels (spec 17 capture: layerSurfaceGeometryBorderRadius 20). */
    static final float CORNER = 20f;
    static native boolean nativeResizePanel(long handle, int index, int widthPx, int heightPx,
                                            float widthM);
    static native boolean nativeSetEnvironment(long handle, String scenePath);
    static native int nativeMaxPanels();
    static native boolean nativeFrame(long handle, float[] stMatrices, float[] out, int dirty);
    static native void nativeRequestExit(long handle);
    static native void nativeRecenter(long handle);
    static native void nativeSetBoundary(long handle, float[] xz);

    /**
     * The play-area boundary to draw, as Monado reports it (STAGE floor
     * points, docs/PLAYSPACE-LINEAGE.md); empty arrays clear it. Any thread.
     */
    public void setBoundary(float[] xs, float[] zs) {
        int n = Math.min(xs.length, zs.length);
        float[] xz = new float[2 * n];
        for (int i = 0; i < n; i++) { xz[2 * i] = xs[i]; xz[2 * i + 1] = zs[i]; }
        glTasks.add(() -> { if (handle != 0) nativeSetBoundary(handle, xz); });
    }
    static native void nativeDestroy(long handle);

    /** Each controller's grip in STAGE (x, y, z, 1 if valid), left (0) then right (1), copied each frame. */
    private final float[] stageGrips = new float[8];

    /**
     * Where a controller is held, in STAGE (where Monado's floor and boundary
     * live), as of the last frame; null when it isn't tracked. Any thread;
     * a reading may be one frame stale.
     */
    public float[] stageGrip(int hand) {
        float[] g = stageGrips;
        int o = 4 * hand;
        if (hand < 0 || hand > 1 || g[o + 3] < 0.5f) return null;
        return new float[] {g[o], g[o + 1], g[o + 2]};
    }

    /** One panel: a surface the native side copies into a quad layer. */
    private static final class Panel {
        int index;
        int width, height;
        int scale = 1;                    // supersample: width and height are scale times the logical size
        SurfaceTexture texture;
        long lastStamp = -1;              // the texture's timestamp at the last redraw
        Surface surface;
        VirtualDisplay display;
        PanelPresentation presentation;   // Betta's screen only
        SimplePresentation simple;        // the dock, or a Betta screen opened on its own panel
        String key;                       // a Betta screen opened on its own panel: its name
        Keyboard keyboard;                // the keyboard panel only
        String app;                       // app windows: the component shown
        int displayId = -1;               // app windows: the display they run on
        boolean auto;                     // app windows: still where the side-by-side layout put it
        float widthDeg;                   // app windows: its width in degrees when placed
        volatile boolean minimized;       // app windows: hidden and paused until opened again
        boolean framework;                // opened for the framework, which launches the app
        int[] limits;                     // app windows: resize limits {minW, maxW, minH, maxH}
        boolean canResize = true;
        int taskId;
        // Where the window sits: yaw (radians) and distance in the plane, height of its centre.
        float yaw, dist, y, widthM;
        Panel owner;                      // a control bar: the window it belongs to
        Panel bar;                        // a window: its control bar
        ControlBar barView;               // a control bar only
    }

    private final Activity activity;
    private final PanelContent.Factory content;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ConcurrentLinkedQueue<Runnable> glTasks = new ConcurrentLinkedQueue<>();
    private final RootClient root;
    private volatile Runnable onSetupFailed;
    private volatile boolean stopping;
    private volatile long handle;

    /** Moves the room's origin to where the head is now (Quick settings > Reset view). */
    public void recenter() {
        long h = handle;
        if (h != 0) nativeRecenter(h);
    }
    private Panel[] panels;
    /** Render thread only. */
    private Panel keyboardPanel;
    /** The app window last pointed into: where the Keyboard button types. */
    private volatile Panel lastApp;
    /** Render thread only: app windows opened so far, and each side's outer edge in degrees. */
    private int appCount;
    private final float[] edgeDeg = new float[2];
    private Panel tray;                       // lists minimised windows; render thread
    private volatile android.widget.LinearLayout trayRow;   // its chips; main thread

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
        if (handle == 0) return false;
        // Any start that names one activity: a launcher tile, a settings page, a share, an
        // uninstall, an open-file. An implicit intent is resolved the way Android would; if that
        // needs a choice, the chooser itself opens in the window and the app it starts stays there.
        android.content.ComponentName target = intent.getComponent();
        if (target == null) {
            android.content.pm.ResolveInfo found = activity.getPackageManager()
                    .resolveActivity(intent, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
            if (found == null || found.activityInfo == null) {
                Log.w(TAG, "escape: nothing answers " + intent);
                return false;
            }
            target = new android.content.ComponentName(found.activityInfo.packageName, found.activityInfo.name);
        }
        if (isVrApp(target.getPackageName())) return false;  // it takes the view itself
        if (!root.ensureStarted()) {
            Log.w(TAG, "escape: no root helper, so " + target.flattenToShortString()
                    + " cannot open in a window");
            return false;
        }
        String component = target.flattenToShortString();
        // A plain launcher start (no data or extras) needs nothing more once the app has a window;
        // a start carrying data is delivered to that window.
        boolean plain = intent.getComponent() != null && intent.getData() == null
                && (intent.getExtras() == null || intent.getExtras().isEmpty())
                && Intent.ACTION_MAIN.equals(intent.getAction());
        String pkg = target.getPackageName();
        glTasks.add(() -> {
            // One window per app. Android keeps an app's task on the display it started on, so a
            // second display for the same app stays black (the start just brings the task forward
            // on the first one), and both windows open at the app's one saved place, on top of each
            // other, so X hits whichever is found first. An app that already has a window gets it
            // back instead: restored if minimised, and a start with data is delivered there.
            Panel open = windowFor(pkg);
            if (open != null) {
                setMinimized(open, false);
                Log.i(TAG, "app window " + open.index + " already shows " + pkg + ": using it");
                if (!plain) root.launchIntent(open.displayId, intent, ok -> {
                    if (!ok) Log.w(TAG, "escape: could not deliver " + intent + " to its window");
                });
                return;
            }
            Panel p = newAppPanel(component);
            if (p == null) {
                Log.w(TAG, "escape: no free panel for " + component);
                main.post(() -> activity.startActivity(intent));
                return;
            }
            int displayId = p.display.getDisplay().getDisplayId();
            Log.i(TAG, "app window " + p.index + " on display " + displayId + ": " + intent);
            RootClient.Result done = ok -> {
                if (!ok) {
                    Log.w(TAG, "escape: root launch failed for " + intent + "; opening it on the flat screen");
                    glTasks.add(() -> closePanel(p));
                    main.post(() -> activity.startActivity(intent));
                }
            };
            if (plain) root.launch(displayId, component, done);
            else root.launchIntent(displayId, intent, done);
        });
        return true;
    }


    /**
     * A new app window with its display and control bar, placed by the
     * side-by-side rule. Render thread. Null: no free panel.
     */
    /** The size of an app window whose activity names none (spec 11). */
    static final int DEFAULT_APP_W = 800, DEFAULT_APP_H = 500;

    private android.content.pm.ActivityInfo activityInfo(String component) {
        try {
            android.content.ComponentName cn = android.content.ComponentName.unflattenFromString(component);
            return cn == null ? null : activity.getPackageManager().getActivityInfo(cn,
                    android.content.pm.PackageManager.GET_META_DATA);
        } catch (android.content.pm.PackageManager.NameNotFoundException | RuntimeException e) {
            return null;
        }
    }

    private static final String PLACES = "betta_home_windows";

    /**
     * The app's own say on resizing (spec 47 section 3): meta-data
     * supports_free_resizing (default true) and free_resizing_limits.
     */
    private void readResizeRules(Panel p, String component) {
        String limits = null;
        try {
            android.content.ComponentName cn = android.content.ComponentName.unflattenFromString(component);
            if (cn != null) {
                android.os.Bundle md = activity.getPackageManager().getActivityInfo(cn,
                        android.content.pm.PackageManager.GET_META_DATA).metaData;
                if (md != null) {
                    p.canResize = md.getBoolean("com.oculus.vrshell.supports_free_resizing", true);
                    limits = md.getString("com.oculus.vrshell.free_resizing_limits");
                }
            }
        } catch (android.content.pm.PackageManager.NameNotFoundException | RuntimeException e) {
            Log.w(TAG, "no manifest data for " + component + ": " + e);
        }
        p.limits = PanelGeometry.resizeLimits(limits);
    }

    private void savePlace(Panel w) {
        if (w.app == null) return;
        activity.getSharedPreferences(PLACES, 0).edit()
                .putFloat(w.app + ":yaw", w.yaw).putFloat(w.app + ":y", w.y)
                .putFloat(w.app + ":widthM", w.widthM)
                .putInt(w.app + ":w", w.width).putInt(w.app + ":h", w.height).apply();
    }

    private Panel newAppPanel(String component) {
            // App windows go outwards from Betta's screen, side by side with a
            // gap: right, left, further right... (spec 47 section 2). The edge
            // of each side is the angle where the next window starts.
            // The size the app asks for: its activity's default width and height, else 800x500
            // (spec 11, "panel activity" start size; the 2D-window path is not read, so this is
            // a guess that it does the same). Dp and px are the same at the display's 160 dpi.
            int w = DEFAULT_APP_W, h = DEFAULT_APP_H;
            android.content.pm.ActivityInfo info = activityInfo(component);
            if (info != null && info.windowLayout != null && info.windowLayout.width > 0
                    && info.windowLayout.height > 0) {
                float density = activity.getResources().getDisplayMetrics().density;
                w = Math.round(info.windowLayout.width / density);
                h = Math.round(info.windowLayout.height / density);
            }
            w = PanelGeometry.clamp(w, PanelGeometry.MIN_W, PanelGeometry.MAX_W);
            h = PanelGeometry.clamp(h, PanelGeometry.MIN_H, PanelGeometry.MAX_H);
            boolean any = false;
            for (Panel q : panels) if (q != null && q.app != null) any = true;
            if (!any) { appCount = 0; edgeDeg[0] = edgeDeg[1] = 0f; }
            int side = (appCount++ % 2 == 0) ? -1 : 1;
            float widthDeg = PanelGeometry.degrees(w, PPD);
            if (edgeDeg[0] == 0f) { edgeDeg[0] = edgeDeg[1] = PanelGeometry.degrees(mainW, PPD) / 2f; }
            int s = side < 0 ? 0 : 1;
            float centreDeg = edgeDeg[s] + GAP_DEG + widthDeg / 2f;
            edgeDeg[s] = centreDeg + widthDeg / 2f;
            float yaw = side * (float) Math.toRadians(centreDeg);
            float r = APP_DIST;
            float wm = widthM(w, r), py = 1.4f;
            // Where the user last left this app's window (saved on every move or resize).
            android.content.SharedPreferences saved = activity.getSharedPreferences(PLACES, 0);
            if (saved.contains(component + ":yaw")) {
                yaw = saved.getFloat(component + ":yaw", yaw);
                py = saved.getFloat(component + ":y", py);
                wm = saved.getFloat(component + ":widthM", wm);
                w = saved.getInt(component + ":w", w);
                h = saved.getInt(component + ":h", h);
            }
            Panel p = addPanel(w, h, wm, (float) (-Math.sin(yaw) * r), py,
                    (float) (-Math.cos(yaw) * r), yaw);
            if (p == null) return null;
            p.app = component;
            p.auto = !saved.contains(component + ":yaw");
            p.widthDeg = PanelGeometry.degrees(w, PPD);
            readResizeRules(p, component);
            DisplayManager dm = activity.getSystemService(DisplayManager.class);
            p.display = dm.createVirtualDisplay("BettaHomeApp" + p.index, w, h, DPI,
                    p.surface, FLAG_DESTROY_CONTENT_ON_REMOVAL);
            p.displayId = p.display.getDisplay().getDisplayId();
            if (windowsPaused) p.display.setSurface(null);
            addBar(p, component.contains("/") ? component.substring(0, component.indexOf('/')) : component, true);
            return p;
    }

    // ---- Windows the framework asks for (docs/PANEL-API.md) ----------------

    private volatile boolean windowsPaused;

    /**
     * Pauses or resumes every app window (not Betta's own screen, the bars or
     * the keyboard). Pause detaches the window's surface, which turns its
     * virtual display off, the contract spec 43 section 3 names for a panel
     * in the background; resume attaches it again. Home calls it with its own
     * pause and resume, so apps stop drawing while a VR app is in front.
     * Whether the framework also pauses the activity on a display with no
     * surface is not confirmed on a headset (see docs/APP-COMPAT.md).
     */
    public void setWindowsPaused(boolean paused) {
        windowsPaused = paused;
        main.post(() -> {
            Panel[] all = panels;
            if (all == null) return;
            for (Panel p : all.clone()) {
                if (p == null || p.app == null || p.display == null) continue;
                p.display.setSurface(paused || p.minimized ? null : p.surface);
                Log.i(TAG, (paused ? "paused " : "resumed ") + p.app + " on display " + p.displayId);
            }
        });
    }

    static final int TRAY_W = 640, TRAY_H = 64;

    /**
     * The tray: a slim panel under the dock listing the minimised windows, one
     * chip each; tapping a chip restores that window. It exists only while some
     * window is minimised. Spec 20 puts "minimise" on the window's strip, and
     * stock keeps minimised apps in its bar; Betta's own arrangement is this
     * tray. Render thread.
     */
    private void refreshTray() {
        java.util.List<String[]> items = new java.util.ArrayList<>();   // {component, label}
        for (Panel q : panels) {
            if (q == null || q.app == null || !q.minimized) continue;
            android.content.pm.ActivityInfo info = activityInfo(q.app);
            String label = info != null ? String.valueOf(info.loadLabel(activity.getPackageManager())) : q.app;
            items.add(new String[]{q.app, label});
        }
        if (items.isEmpty()) {
            if (tray != null) closePanel(tray);
            return;
        }
        if (tray == null) {
            Panel dock = null;
            for (Panel q : panels) if (q != null && "dock".equals(q.key)) dock = q;
            Panel m = panels[0];
            float wM = widthM(TRAY_W, MAIN_DIST);
            float edgeY = dock != null ? dock.y - dock.widthM * dock.height / dock.width / 2f
                                       : m.y - m.widthM * m.height / m.width / 2f;
            Panel t = addPanel(TRAY_W, TRAY_H, wM, 0, edgeY - 0.04f - wM * TRAY_H / TRAY_W / 2f, -MAIN_DIST, 0);
            if (t == null) { Log.w(TAG, "no free panel for the tray"); return; }
            t.key = "tray";
            tray = t;
            showSimple(t, (ui, act) -> {
                android.widget.LinearLayout row = new android.widget.LinearLayout(ui);
                row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
                row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                row.setBackgroundColor(android.graphics.Color.argb(200, 30, 36, 54));
                trayRow = row;
                return new PanelContent() { @Override public android.view.View view() { return row; } };
            });
        }
        main.post(() -> {
            android.widget.LinearLayout row = trayRow;
            if (row == null) return;
            row.removeAllViews();
            for (String[] it : items) {
                android.widget.TextView chip = new android.widget.TextView(row.getContext());
                chip.setText("▢ " + it[1]);
                chip.setTextSize(18);
                chip.setTextColor(android.graphics.Color.WHITE);
                chip.setPadding(24, 8, 24, 8);
                chip.setOnClickListener(v -> glTasks.add(() -> restoreMinimized(it[0], -1)));
                row.addView(chip);
            }
        });
    }

    /**
     * Minimises or restores an app window (render thread): hidden, with its
     * control bar, and its display's surface detached so the app stops drawing
     * (the same pause as {@link #setWindowsPaused}). Spec 20: "minimise" is a
     * system action on the window's strip. Betta has no recents shelf yet, so
     * a minimised window comes back when the app is opened again.
     */
    private void setMinimized(Panel w, boolean minimized) {
        if (w == null || w.app == null || w.minimized == minimized || panels[w.index] != w) return;
        w.minimized = minimized;
        if (minimized && drag != null && drag.window == w) {
            nativeEndDrag(handle, new float[4]);
            drag = null;
        }
        nativeSetPanelHidden(handle, w.index, minimized);
        if (w.bar != null) nativeSetPanelHidden(handle, w.bar.index, minimized);
        VirtualDisplay display = w.display;
        main.post(() -> {
            if (display != null) display.setSurface(minimized || windowsPaused ? null : w.surface);
        });
        Log.i(TAG, (minimized ? "minimised " : "restored ") + w.app + " on display " + w.displayId);
        refreshTray();
    }

    /** The app window showing this package (opened by Home or by the framework), or null. Render thread. */
    static final String WINDOW_LIST = "appwindows";

    /**
     * Opens the per-app window list for this app (see {@link AppWindowList}) above the universal
     * bar, or closes it if that app's list is already open. Returns false, and does nothing, when the
     * app has no open window, so the caller launches it as before. Any thread.
     */
    public boolean showAppWindows(String pkg) {
        if (handle == 0 || pkg == null || windowFor(pkg) == null) return false;
        glTasks.add(() -> toggleWindowList(pkg));
        return true;
    }

    private String listPkg;   // render thread: the app the open window list is for

    private void toggleWindowList(String pkg) {
        boolean same = false;
        for (Panel q : panels) {
            if (q != null && WINDOW_LIST.equals(q.key)) { same = pkg.equals(listPkg); closePanel(q); }
        }
        if (same) return;
        Panel bar = null;
        for (Panel q : panels) if (q != null && "dock".equals(q.key)) bar = q;
        if (bar == null) return;
        java.util.List<AppWindowList.Row> rows = new java.util.ArrayList<>();
        android.content.pm.PackageManager pm = activity.getPackageManager();
        CharSequence label = pkg;
        android.graphics.drawable.Drawable icon = null;
        try {
            label = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0));
            icon = pm.getApplicationIcon(pkg);
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            Log.w(TAG, "window list: no package " + pkg);
        }
        for (Panel q : panels) {
            if (q == null || q.app == null || !q.app.startsWith(pkg + "/")) continue;
            rows.add(new AppWindowList.Row(label.toString(), icon, q.minimized, q.displayId));
        }
        if (rows.isEmpty()) return;
        int w = AppWindowList.WIDTH_DP, h = AppWindowList.heightFor(rows.size());
        // On the bar's own plane, straight above its top edge with a small gap, centred.
        float pitch = (float) Math.toRadians(BAR_PITCH_DEG);
        float barH = bar.widthM * bar.height / bar.width;
        float wM = bar.widthM / bar.width * w;
        float hM = bar.widthM / bar.width * h;
        float d = barH / 2f + LIST_GAP_M + hM / 2f;
        float y = bar.y + (float) Math.cos(pitch) * d;
        float dist = bar.dist - (float) Math.sin(pitch) * d;
        Panel p = addPanel(w, h, wM, 0, y, -dist, 0);
        if (p == null) { Log.w(TAG, "no free panel for the window list"); return; }
        p.key = WINDOW_LIST;
        p.dist = dist;
        listPkg = pkg;
        nativeSetPanelPitch(handle, p.index, pitch, 0f);
        nativeSetPanelCorners(handle, p.index, 20f, 20f);   // all corners at the panel radius
        final java.util.List<AppWindowList.Row> shown = rows;
        showSimple(p, (ui, act) -> {
            AppWindowList v = new AppWindowList(ui, io.github.bubbagum88.questshell.core.Themes.current(ui), shown,
                    (displayId, wasMinimized) -> glTasks.add(() -> {
                        for (Panel q : panels) {
                            if (q != null && q.app != null && q.displayId == displayId) {
                                setMinimized(q, io.github.bubbagum88.questshell.core.AppWindowRules.tapMinimises(wasMinimized));
                            }
                        }
                        for (Panel q : panels) if (q != null && WINDOW_LIST.equals(q.key)) closePanel(q);
                    }));
            return new PanelContent() { @Override public android.view.View view() { return v; } };
        });
        Log.i(TAG, "window list for " + pkg + ": " + rows.size() + " row(s)");
    }
    static final float LIST_GAP_M = 0.012f;

    private Panel windowFor(String pkg) {
        for (Panel q : panels) {
            if (q != null && q.app != null && q.app.startsWith(pkg + "/")) return q;
        }
        return null;
    }

    /** Restores a minimised window by component, or by display id. Render thread. */
    private boolean restoreMinimized(String component, int displayId) {
        for (Panel q : panels) {
            if (q == null || q.app == null || !q.minimized) continue;
            if ((component != null && component.equals(q.app)) || (displayId >= 0 && q.displayId == displayId)) {
                setMinimized(q, false);
                return true;
            }
        }
        return false;
    }

    /** Told when a window opened for the framework closes (control bar, or Home leaving). */
    public interface PanelClosedListener { void onPanelClosed(int displayId); }

    private static volatile HomeRenderer current;
    private static volatile PanelClosedListener closedListener;
    /** task id -> display id, for windows opened for the framework. */
    private final java.util.concurrent.ConcurrentHashMap<Integer, Integer> frameworkTasks =
            new java.util.concurrent.ConcurrentHashMap<>();

    /** The running Home, or null. */
    public static HomeRenderer current() { return current; }

    /** The framework's task for a window ended: close the window, without telling the framework back. */
    public void closeFrameworkWindow(int displayId) {
        glTasks.add(() -> {
            if (panels == null) return;
            for (Panel q : panels) {
                if (q != null && q.framework && q.displayId == displayId) {
                    q.framework = false;
                    if (q.taskId > 0) frameworkTasks.remove(q.taskId);
                    closePanel(q);
                    return;
                }
            }
        });
    }

    public static void setPanelClosedListener(PanelClosedListener l) { closedListener = l; }

    /**
     * Makes a window for an app the framework is about to launch and returns
     * its display id; the framework launches the app on it. Any thread. -1: open
     * it on display 0 as usual (Home not ready, a VR app, no free panel, or no
     * answer within timeoutMs). A task that already has an open window gets that
     * window's display again.
     */
    public int requestFrameworkWindow(String pkg, String component, int taskId, long timeoutMs) {
        if (handle == 0 || panels == null || pkg == null || component == null) return -1;
        if (isVrApp(pkg)) return -1;
        if (taskId > 0) {
            Integer open = frameworkTasks.get(taskId);
            if (open != null) {
                glTasks.add(() -> restoreMinimized(null, open));
                return open;
            }
        }
        java.util.concurrent.atomic.AtomicBoolean abandoned = new java.util.concurrent.atomic.AtomicBoolean();
        java.util.concurrent.ArrayBlockingQueue<Integer> result = new java.util.concurrent.ArrayBlockingQueue<>(1);
        glTasks.add(() -> {
            Panel p = abandoned.get() ? null : newAppPanel(component);
            if (p == null) { result.offer(-1); return; }
            p.framework = true;
            p.taskId = taskId;
            if (taskId > 0) frameworkTasks.put(taskId, p.displayId);
            Log.i(TAG, "framework window " + p.index + " on display " + p.displayId + ": " + component
                    + " (task " + taskId + ")");
            if (abandoned.get()) { closePanel(p); return; }
            result.offer(p.displayId);
        });
        try {
            Integer id = result.poll(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS);
            if (id != null) return id;
        } catch (InterruptedException ignored) { }
        abandoned.set(true);
        return -1;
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

    // ---- The dock and Betta's own screens as separate panels ----------------

    private volatile PanelContent.Factory dock;

    /**
     * Stock Betta's arrangement: the dock is its own panel under the main
     * panel (and its control bar), the Library alone on the main panel. Set
     * before {@link #start}; without it the main panel holds everything.
     */
    public void setDock(PanelContent.Factory dock) { this.dock = dock; }

    private volatile int dockExtraW;

    /**
     * Extra width for the bar panel, split evenly on both sides (the debug
     * tab's room, spec 60 section 6); the bar keeps its pixels per degree
     * and stays centred. Set before {@link #start}.
     */
    public void setDockExtraWidth(int px) { this.dockExtraW = Math.max(0, px); }

    /** Stock's bar (decomp-vs-lineage section 1): 68 px tall (spec 17 capture), about 799 px (50 degrees) wide. */
    static final int DOCK_W = 799, DOCK_H = 68;

    /**
     * Where the universal bar sits: its own panel right in front of the user, below and
     * much closer than the main panel, tilted to face up at the eyes. Numbers from VrShell's
     * taskbar placement (libshell, the taskbar space controller's default origin, v50):
     * 0.42 m below the eyes, 0.7 m out, pitched 21.8 degrees. Read from the native constants;
     * which constant is which is inferred from their values, not confirmed on a headset.
     */
    static final float BAR_DIST = 0.7f, BAR_BELOW_EYES = 0.42f, BAR_PITCH_DEG = -21.8f;
    /** Eye height the panels are given against (home.c drops panels by the same 1.6 m in LOCAL). */
    static final float EYE_Y = 1.6f;

    /**
     * Polls Monado's playspace file (20 times a second; Monado rewrites it about 20 times
     * per hold) for the hold-to-recenter progress and completed recenters, and hands them
     * to the native ring (RecenterSignal has the format). Stops with the renderer.
     */
    private void startRecenterWatch() {
        new Thread(() -> {
            java.io.File f = new java.io.File("/dev/q1track/playspace");
            io.github.bubbagum88.questshell.core.RecenterSignal last = null;
            float sentHold = -1;
            while (!stopping) {
                String text = null;
                if (f.canRead()) {
                    try {
                        text = new String(java.nio.file.Files.readAllBytes(f.toPath()),
                                java.nio.charset.StandardCharsets.UTF_8);
                    } catch (java.io.IOException ignored) { }
                }
                io.github.bubbagum88.questshell.core.RecenterSignal now =
                        io.github.bubbagum88.questshell.core.RecenterSignal.parse(text);
                boolean done = io.github.bubbagum88.questshell.core.RecenterSignal.completed(last, now);
                if (done || now.hold != sentHold) {
                    final float hold = now.hold;
                    glTasks.add(() -> { if (handle != 0) nativeSetRecenterRing(handle, hold, done); });
                    sentHold = now.hold;
                    if (done) Log.i(TAG, "recenter " + now.seq + " done: ring closes");
                }
                last = now;
                SystemClock.sleep(50);
            }
        }, "betta-home-recenter").start();
    }

    /** Render thread: the dock panel, the universal bar in front of the user (see BAR_DIST). */
    private void addDock(Panel mainPanel, PanelContent.Factory factory) {
        int w = DOCK_W + dockExtraW;
        float wM = widthM(w, BAR_DIST);   // same pixels per degree as the main panel, at its own distance
        Panel d = addPanel(w, DOCK_H, wM, 0, EYE_Y - BAR_BELOW_EYES, -BAR_DIST, 0);
        if (d == null) { Log.w(TAG, "no free panel for the dock"); return; }
        d.key = "dock";
        d.dist = BAR_DIST;
        nativeSetPanelPitch(handle, d.index, (float) Math.toRadians(BAR_PITCH_DEG), 0f);
        showSimple(d, factory);
        addBarHandle(d);
    }

    /**
     * The universal bar's grab handle: a short pill a little under the bar (stock
     * shows a small grab handle under its panels, spec 59 / isaac's screenshots).
     * Pointing at it and pulling the trigger moves the bar, as a control bar moves
     * its window. Its own size and look; only the idea is stock's.
     */
    static final int HANDLE_W = 96, HANDLE_H = 8;
    static final float HANDLE_GAP_M = 0.012f;

    private void addBarHandle(Panel bar) {
        float metresPerPx = bar.widthM / bar.width;
        float wM = metresPerPx * HANDLE_W;
        float barHm = metresPerPx * bar.height;
        float y = bar.y - barHm / 2f - HANDLE_GAP_M - metresPerPx * HANDLE_H / 2f;
        Panel hp = addPanel(HANDLE_W, HANDLE_H, wM, 0, y, -bar.dist, bar.yaw);
        if (hp == null) { Log.w(TAG, "no free panel for the bar's handle"); return; }
        hp.key = "barhandle";
        hp.owner = bar;
        bar.bar = hp;
        nativeSetPanelPitch(handle, hp.index, (float) Math.toRadians(BAR_PITCH_DEG), bar.yaw);
        nativeSetPanelCorners(handle, hp.index, HANDLE_H / 2f, HANDLE_H / 2f);   // a pill
        nativeSetBarGap(handle, hp.index, HANDLE_GAP_M);
        showSimple(hp, (ui, act) -> {
            android.view.View v = new android.view.View(ui);
            v.setBackgroundColor(0xFFB8C2CC);   // light grey pill (the corner mask rounds it)
            return new PanelContent() { @Override public android.view.View view() { return v; } };
        });
    }

    private void showSimple(Panel p, PanelContent.Factory factory) {
        DisplayManager dm = activity.getSystemService(DisplayManager.class);
        p.display = dm.createVirtualDisplay("BettaHomeScreen" + p.index, p.width, p.height, DPI,
                p.surface, 0);
        main.post(() -> {
            p.simple = new SimplePresentation(activity, p.display.getDisplay(), factory, this::openAppWindow);
            p.simple.show();
        });
    }

    /**
     * Opens one of Betta's screens (Settings, Quick settings...) on its own
     * panel in front of the main one, with a control bar to close it; asking
     * again for the same {@code key} closes it. Any thread.
     */
    public void toggleScreen(String key, String title, int widthPx, int h, PanelContent.Factory factory) {
        // A window of W pixels covers W / ppd degrees at any distance (spec 47), so a screen no
        // wider than the main panel stays inside its span and never reaches the app windows beside it.
        final int w = Math.min(widthPx, mainW);
        glTasks.add(() -> {
            if (handle == 0) return;
            for (Panel q : panels) {
                if (q != null && key.equals(q.key)) { closePanel(q); return; }
            }
            Panel m = panels[0];
            float dist = MAIN_DIST - 0.3f;
            float wm = widthM(w, dist);
            Panel p = addPanel(w, h, wm, 0, m.y, -dist, 0);
            if (p == null) { Log.w(TAG, "no free panel for " + key); return; }
            p.key = key;
            showSimple(p, factory);
            addBar(p, title, true);
        });
    }

    /**
     * Opens a screen on a panel of its own like {@link #toggleScreen}, but
     * replaces one already open under the same key instead of closing it, and
     * can leave out the control bar (a system dialog has none: it closes
     * through its own buttons).
     */
    public void openScreen(String key, String title, int widthPx, int h, PanelContent.Factory factory,
                           boolean withBar) {
        final int w = Math.min(widthPx, mainW);
        glTasks.add(() -> {
            if (handle == 0) return;
            for (Panel q : panels) {
                if (q != null && key.equals(q.key)) closePanel(q);
            }
            Panel m = panels[0];
            float dist = MAIN_DIST - 0.3f;
            Panel p = addPanel(w, h, widthM(w, dist), 0, m.y, -dist, 0);
            if (p == null) { Log.w(TAG, "no free panel for " + key); return; }
            p.key = key;
            showSimple(p, factory);
            if (withBar) addBar(p, title, true);
            Log.i(TAG, "screen " + key + " opened, " + w + "x" + h + (withBar ? "" : ", no bar"));
        });
    }

    /** Closes the screen open under this key, if any. */
    public void closeScreen(String key) {
        glTasks.add(() -> {
            if (handle == 0) return;
            for (Panel q : panels) {
                if (q != null && key.equals(q.key)) { closePanel(q); Log.i(TAG, "screen " + key + " closed"); }
            }
        });
    }

    private Panel addPanel(int w, int h, float widthM, float x, float y, float z, float yaw) {
        int index = nativeAddPanel(handle, w, h, widthM, x, y, z, yaw);
        if (index < 0) return null;
        Panel p = new Panel();
        p.index = index;
        p.width = w;
        p.height = h;
        p.widthM = widthM;
        p.y = y;
        p.yaw = yaw;
        p.dist = (float) Math.hypot(x, z);
        p.texture = new SurfaceTexture(nativePanelTexture(handle, index));
        p.texture.setDefaultBufferSize(w, h);
        p.surface = new Surface(p.texture);
        panels[index] = p;
        return p;
    }

    /** Puts a window's control bar just under it, same yaw and distance, same width. */
    private void placeBar(Panel w) {
        Panel b = w.bar;
        if (b == null) return;
        float heightM = w.widthM * w.height / w.width;
        if ("barhandle".equals(b.key)) {
            // The universal bar's grab handle keeps its own width, a gap below the bar.
            float handleH = b.widthM * b.height / b.width;
            b.y = w.y - heightM / 2f - HANDLE_GAP_M - handleH / 2f;
            b.yaw = w.yaw;
            b.dist = w.dist;
            place(b);
            return;
        }
        float barH = w.widthM * ControlBar.H / (w.width / w.scale);
        b.widthM = w.widthM;
        b.y = w.y - heightM / 2f - barH / 2f;   // joined under the window, no gap (stock)
        b.yaw = w.yaw;
        b.dist = w.dist;
        place(b);
    }

    // ---- Dragging a tile off the universal bar (spec 60 section 5) ----------------------------

    /** Told how a drag off the bar ended. Called on the main thread. */
    public interface BarDragListener {
        /**
         * @param onDropArea the pointer let go over the drop layer (never when the drag was cancelled)
         * @param v where on the drop layer: 0 at its top, away from the bar, to 1 at the bottom;
         *     core {@code BarActions.dropUnpins} decides what that means
         */
        void onEnd(boolean onDropArea, float v);
    }

    static final String BAR_DROP = "bardrop", BAR_DRAG = "bardrag";
    /** The dragged icon's size in panel pixels, and how far in front of the surface it floats. */
    static final int GHOST_PX = 56;
    static final float GHOST_LIFT_M = 0.01f;

    private static final class BarDrag {
        Panel drop, ghost;
        BarDragListener listener;
        boolean over;
        volatile android.widget.TextView hint;
        volatile android.widget.ImageView icon;
        float pitch;
        float widthM;
    }

    private BarDrag barDrag;   // render thread

    /**
     * Starts dragging an app off the universal bar, called while the pointer is still pressed (the bar's
     * hold timer fired). The icon follows the pointer on a layer of its own; for an app that can be
     * removed a drop layer opens on the bar's plane: bar width plus 140 dp wide, 286 dp high, its centre
     * 218 dp above the bar's. When the pointer is let go the listener is told where. Any thread.
     */
    public void startBarDrag(android.graphics.drawable.Drawable icon, boolean removable, BarDragListener listener) {
        glTasks.add(() -> beginBarDrag(icon, removable, listener));
    }

    /** Ends a drag without a drop (the listener is told it ended off the drop layer). Any thread. */
    public void cancelBarDrag() {
        glTasks.add(() -> endBarDrag(false, 0f));
    }

    private void beginBarDrag(android.graphics.drawable.Drawable icon, boolean removable, BarDragListener l) {
        if (handle == 0 || barDrag != null) return;
        Panel bar = null;
        for (Panel q : panels) if (q != null && "dock".equals(q.key)) bar = q;
        if (bar == null) return;
        BarDrag bd = new BarDrag();
        bd.listener = l;
        bd.pitch = (float) Math.toRadians(BAR_PITCH_DEG);
        float mpp = bar.widthM / bar.width;
        if (removable) {
            int w = bar.width + io.github.bubbagum88.questshell.core.BarActions.DROP_EXTRA_WIDTH_DP;
            int h = io.github.bubbagum88.questshell.core.BarActions.DROP_HEIGHT_DP;
            float d = mpp * io.github.bubbagum88.questshell.core.BarActions.DROP_OFFSET_DP;
            float dist = bar.dist - (float) Math.sin(bd.pitch) * d;
            Panel drop = addPanel(w, h, mpp * w, 0, bar.y + (float) Math.cos(bd.pitch) * d, -dist, 0);
            if (drop != null) {
                drop.key = BAR_DROP;
                drop.dist = dist;
                nativeSetPanelPitch(handle, drop.index, bd.pitch, 0f);
                nativeSetPanelCorners(handle, drop.index, 20f, 20f);
                showSimple(drop, (ui, act) -> {
                    io.github.bubbagum88.questshell.core.Theme t = io.github.bubbagum88.questshell.core.Themes.current(ui);
                    android.widget.FrameLayout root = new android.widget.FrameLayout(ui);
                    root.setBackgroundColor(t.surface);
                    android.widget.TextView hint = new android.widget.TextView(ui);
                    hint.setText("Remove from bar");
                    hint.setTextColor(t.text);
                    hint.setTextSize(18);
                    hint.setVisibility(android.view.View.INVISIBLE);   // shows while the pointer is over the layer
                    android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(
                            android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                            android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                            android.view.Gravity.TOP | android.view.Gravity.CENTER_HORIZONTAL);
                    lp.topMargin = 48;
                    root.addView(hint, lp);
                    bd.hint = hint;
                    return new PanelContent() { @Override public android.view.View view() { return root; } };
                });
                bd.drop = drop;
            } else {
                Log.w(TAG, "no free panel for the bar's drop layer");
            }
        }
        Panel ghost = addPanel(GHOST_PX, GHOST_PX, mpp * GHOST_PX, 0, bar.y, -bar.dist, 0);
        if (ghost != null) {
            ghost.key = BAR_DRAG;
            bd.widthM = mpp * GHOST_PX;
            nativeSetPanelPitch(handle, ghost.index, bd.pitch, 0f);
            nativeSetPanelCorners(handle, ghost.index, 12f, 12f);
            nativeSetPanelPassive(handle, ghost.index, true);   // the ray sees through it to the drop layer
            showSimple(ghost, (ui, act) -> {
                android.widget.ImageView v = new android.widget.ImageView(ui);
                v.setImageDrawable(icon);
                v.setBackgroundColor(io.github.bubbagum88.questshell.core.Themes.current(ui).tileBg);
                bd.icon = v;
                return new PanelContent() { @Override public android.view.View view() { return v; } };
            });
            bd.ghost = ghost;
        }
        barDrag = bd;
        Log.i(TAG, "bar drag started" + (bd.drop != null ? " with a drop layer" : ""));
    }

    /** Render thread, once a frame while a bar drag is on. */
    private void stepBarDrag(float[] out, int hit) {
        BarDrag bd = barDrag;
        boolean over = bd.drop != null && hit == bd.drop.index;
        if (over != bd.over) {
            bd.over = over;
            // Over the layer the remove hint shows and the icon takes a tint; leaving undoes both.
            main.post(() -> {
                if (bd.hint != null) bd.hint.setVisibility(over ? android.view.View.VISIBLE : android.view.View.INVISIBLE);
                if (bd.icon != null) {
                    if (over) bd.icon.setColorFilter(0x66000000, android.graphics.PorterDuff.Mode.SRC_ATOP);
                    else bd.icon.clearColorFilter();
                }
            });
        }
        if (hit >= 0 && bd.ghost != null) {
            // On the surface under the pointer, a little toward the user along that surface's normal.
            float nx = 0f, ny = -(float) Math.sin(bd.pitch), nz = (float) Math.cos(bd.pitch);
            nativeSetPanelPose(handle, bd.ghost.index, bd.widthM, out[5] + nx * GHOST_LIFT_M,
                    out[6] + ny * GHOST_LIFT_M, out[7] + nz * GHOST_LIFT_M, 0f);
        }
        boolean released = out[3] <= 0.5f;
        boolean cancelled = out[4] > 0.5f || stopping;
        if (released || cancelled) endBarDrag(over && !cancelled, out[2]);
    }

    private void endBarDrag(boolean onDropArea, float v) {
        BarDrag bd = barDrag;
        if (bd == null) return;
        barDrag = null;
        if (bd.ghost != null) closePanel(bd.ghost);
        if (bd.drop != null) closePanel(bd.drop);
        BarDragListener l = bd.listener;
        Log.i(TAG, "bar drag ended" + (onDropArea ? " on the drop layer, v " + v : ""));
        if (l != null) main.post(() -> l.onEnd(onDropArea, v));
    }

    private void place(Panel p) {
        nativeSetPanelPose(handle, p.index, p.widthM, (float) (-Math.sin(p.yaw) * p.dist), p.y,
                (float) (-Math.cos(p.yaw) * p.dist), p.yaw);
    }

    /** Gives a window its control bar (render thread). */
    private void addBar(Panel w, String title, boolean closable) {
        // Back goes to the app in the window as the Back key on its display, which is
        // what an Android app expects from a back button (spec 20: back is a custom
        // action the window's side handles).
        addBar(w, title, closable ? () -> glTasks.add(() -> closePanel(w)) : null,
                w.app != null ? "\u2013" : null, () -> glTasks.add(() -> setMinimized(w, true)),
                w.app != null ? () -> back(w) : null);
    }


    /**
     * A control bar with its own buttons (left to right: close, the middle
     * button, back), each null for none. Main thread runs the callbacks.
     */
    private void addBar(Panel w, String title, Runnable onClose, String minLabel, Runnable onMin,
                        Runnable onBack) {
        Panel b = addPanel(w.width / w.scale, ControlBar.H, w.widthM, 0, 0, -1, 0);
        if (b == null) { Log.w(TAG, "no free panel for a control bar"); return; }
        b.owner = w;
        w.bar = b;
        // A window and its bar read as one rounded card: the window's top corners, the bar's bottom.
        nativeSetPanelCorners(handle, w.index, CORNER * w.scale, 0f);
        nativeSetPanelCorners(handle, b.index, 0f, CORNER);
        // An app window that can be resized shows its corner handle when the pointer is
        // in a corner zone (the same zone startCornerResize uses).
        if (w.app != null && w.canResize) {
            nativeSetPanelHandles(handle, w.index, PanelGeometry.RESIZE_EDGE_DP * w.scale);
        }
        placeBar(w);
        DisplayManager dm = activity.getSystemService(DisplayManager.class);
        b.display = dm.createVirtualDisplay("BettaHomeBar" + b.index, w.width / w.scale, ControlBar.H, DPI, b.surface, 0);
        main.post(() -> {
            b.barView = new ControlBar(activity, b.display.getDisplay(), title, onClose, minLabel, onMin, onBack);
            b.barView.show();
        });
    }

    private static final class Drag {
        boolean byGrip;   // started with the grip button: held until the grip is let go
        Panel window, bar;
        boolean resize;
        int w0, h0;
    }
    /** Render thread only: the move or resize under way. The native side follows the pointer. */
    private Drag drag;

    /** Grab on a control bar: the buttons are touches, the grip resizes, the rest moves. */
    private boolean startDrag(Panel bar, float xPx) {
        Panel w = bar.owner;
        if (w == null) return false;
        if ("barhandle".equals(bar.key)) return beginDrag(w, bar, false, 1);   // the whole handle moves the bar
        // The buttons at the left end are touches, not a drag; the rest of the strip moves
        // the window, and the grip at the right end resizes it.
        if (xPx < ControlBar.BUTTONS_W) return false;
        boolean resize = xPx > bar.width - ControlBar.GRIP_W;
        return beginDrag(w, bar, resize, 1);
    }

    /**
     * Grab on a window's corner: a resize, as the system does it (spec 47
     * section 3: the four corners are the resize handles, and the pointer
     * counts as on one within 24 dp of the sides). Only an app window that
     * allows free resizing; anywhere else the grab is a touch for the app.
     */
    private boolean startCornerResize(Panel w, float xPx, float yPx) {
        if (w.app == null || w.bar == null || !w.canResize) return false;
        int side = PanelGeometry.resizeCorner(xPx, yPx, w.width, w.height,
                PanelGeometry.RESIZE_EDGE_DP * w.scale);
        if (side == 0) return false;
        Log.i(TAG, "resize from the " + (side < 0 ? "left" : "right") + " corner of " + w.app);
        return beginDrag(w, w.bar, true, side);
    }

    /**
     * Grip button on a panel: move it while the grip is held, from anywhere on it (stock:
     * hold grip on a window to move it). A window, the Library or the universal bar,
     * pointed at directly or through its bar or handle; panels with no bar stay put.
     */
    private boolean startGripMove(Panel q) {
        Panel w = q.owner != null ? q.owner : q;
        if (w.bar == null) return false;
        if (!beginDrag(w, w.bar, false, 1)) return false;
        drag.byGrip = true;
        Log.i(TAG, "grip move of panel " + w.index + (w.key != null ? " (" + w.key + ")" : ""));
        return true;
    }

    private boolean beginDrag(Panel w, Panel bar, boolean resize, int side) {
        Drag d = new Drag();
        d.window = w;
        d.bar = bar;
        d.resize = resize;
        if (d.resize && !w.canResize) return false;   // the app opts out of free resizing
        d.w0 = w.width;
        d.h0 = w.height;
        int[] lim = w.limits != null ? w.limits : PanelGeometry.resizeLimits(null);
        float lo = Math.max(lim[0] / (float) d.w0, lim[2] / (float) d.h0);
        float hi = Math.min(lim[1] / (float) d.w0, lim[3] / (float) d.h0);
        nativeBeginDrag(handle, w.index, bar.index, d.resize, side, lo, hi, PanelGeometry.degrees(d.w0, PPD));
        drag = d;
        return true;
    }

    /** Release: a move is kept; a resize becomes real pixels (and a sharp window again). */
    private void endDrag() {
        Drag d = drag;
        drag = null;
        if (d == null) return;
        float[] r = new float[4];
        nativeEndDrag(handle, r);
        Panel w = d.window;
        // A move puts the window where the user wants it: the layout leaves it alone.
        // A resize keeps it in the layout, which then makes room (spec 47 section 2).
        if (!d.resize) w.auto = false;
        w.yaw = r[0];
        w.y = r[1];
        w.widthM = r[2];
        if (!d.resize || Math.abs(r[3] - 1f) < 0.01f) { placeBar(w); if (!w.auto) savePlace(w); return; }
        int nw = Math.round(d.w0 * r[3]), nh = Math.round(d.h0 * r[3]);
        if (!nativeResizePanel(handle, w.index, nw, nh, w.widthM)) { placeBar(w); return; }
        w.width = nw;
        w.height = nh;
        w.texture.setDefaultBufferSize(nw, nh);
        if (w.display != null) w.display.resize(nw, nh, DPI);
        // The bar is as wide as the window.
        Panel b = w.bar;
        if (b != null && nativeResizePanel(handle, b.index, nw, ControlBar.H, w.widthM)) {
            b.width = nw;
            b.texture.setDefaultBufferSize(nw, ControlBar.H);
            if (b.display != null) b.display.resize(nw, ControlBar.H, DPI);
        }
        placeBar(w);
        if (w.auto) relayout(); else savePlace(w);
        Log.i(TAG, "window " + w.index + " resized to " + nw + "x" + nh + " px");
    }

    /**
     * VrShell's side-by-side layout (spec 47 section 2, read from libshell's
     * layout code): whenever a window's size changes or one closes, the
     * windows are laid edge to edge again with a fixed gap, so a window that
     * grows pushes its outer neighbours out and a closed one leaves no hole.
     * VrShell keeps the window being resized still and moves the rest, the
     * centre slot included. Betta keeps its own screen still instead (it is
     * Home's centre), and packs each side outward from its edge. Only
     * auto-placed windows take part; a window the user moved stays put.
     * Minimised windows keep their slot, so they come back where they were.
     */
    private void relayout() {
        float half = PanelGeometry.degrees(mainW, PPD) / 2f;
        for (int s = 0; s < 2; s++) {
            final boolean right = s == 0;   // newAppPanel: side -1 (yaw < 0) is slot 0
            java.util.List<Panel> row = new java.util.ArrayList<>();
            for (Panel q : panels) {
                if (q == null || q.app == null || !q.auto || q.yaw == 0f) continue;
                if ((q.yaw < 0f) == right) row.add(q);
            }
            row.sort((a, b) -> Float.compare(Math.abs(a.yaw), Math.abs(b.yaw)));
            float[] widths = new float[row.size()];
            for (int i = 0; i < widths.length; i++) {
                widths[i] = PanelGeometry.degrees(row.get(i).width, PPD);
            }
            float[] centres = PanelGeometry.packOutward(half, widths, GAP_DEG);
            for (int i = 0; i < centres.length; i++) {
                Panel q = row.get(i);
                q.widthDeg = widths[i];
                float yaw = (right ? -1f : 1f) * (float) Math.toRadians(centres[i]);
                if (yaw == q.yaw) continue;
                q.yaw = yaw;
                place(q);
                placeBar(q);
            }
            edgeDeg[s] = centres.length == 0 ? half
                    : centres[centres.length - 1] + widths[widths.length - 1] / 2f;
        }
    }

    private void closePanel(Panel p) {
        if (p.bar != null) { Panel b = p.bar; p.bar = null; closePanel(b); }
        if (p.owner != null) p.owner.bar = null;
        if (p.framework) {
            if (p.taskId > 0) frameworkTasks.remove(p.taskId);
            PanelClosedListener l = closedListener;
            if (l != null && p.displayId >= 0) l.onPanelClosed(p.displayId);
        }
        if (drag != null && (drag.window == p || drag.window == p.owner)) {
            nativeEndDrag(handle, new float[4]);
            drag = null;
        }
        panels[p.index] = null;
        if (p == tray) { tray = null; trayRow = null; }
        if (p.app != null && p.minimized) refreshTray();
        if (p.app != null && p.auto) { Log.i(TAG, "closed " + p.app + ": windows close up"); relayout(); }
        if (lastApp == p) lastApp = null;
        nativeRemovePanel(handle, p.index);
        VirtualDisplay display = p.display;
        main.post(() -> {
            if (p.presentation != null) {
                p.presentation.dismiss();
                p.presentation.destroyContent();
            }
            if (p.simple != null) {
                p.simple.dismiss();
                p.simple.destroyContent();
            }
            if (p.keyboard != null) p.keyboard.dismiss();
            if (p.barView != null) p.barView.dismiss();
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
        handle = nativeCreate(activity, activity.getIntent().getBooleanExtra(EXTRA_OVERLAY, false));
        current = this;
        if (handle == 0) {
            Log.e(TAG, "OpenXR setup failed; see the lines above");
            main.post(failure());
            return;
        }
        int max = nativeMaxPanels();
        panels = new Panel[max];
        Panel home = addPanel(mainW * SS, mainH * SS, widthM(mainW, MAIN_DIST), 0, 1.4f, -MAIN_DIST, 0);
        Log.i(TAG, "panel model: " + PPD + " px per degree, supersample " + SS + ", Betta's screen " + PanelGeometry.degrees(mainW, PPD) + " degrees wide");
        if (home == null) {
            Log.e(TAG, "no panel for Betta's screen");
            nativeDestroy(handle);
            handle = 0;
            main.post(failure());
            return;
        }
        DisplayManager dm = activity.getSystemService(DisplayManager.class);
        // Flags 0: a private display that shows only this app's own windows.
        home.scale = SS;
        home.display = dm.createVirtualDisplay("BettaHomePanel", mainW * SS, mainH * SS, DPI * SS, home.surface, 0);
        // Betta's own screen: no close (Home is the HOME app; leaving it drops to the flat
        // launcher) and the keyboard button where a window has minimise. Replaces the old top bar.
        addBar(home, mainTitle, null, "\u2328", this::openKeyboardForApp, null);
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
        PanelContent.Factory dockFactory = dock;
        if (dockFactory != null) addDock(home, dockFactory);

        // The chosen home (spec 50): read and copied off this thread, drawn from here.
        new Thread(() -> {
            String scene = HomeEnvironmentLoader.chosenScene(activity);
            if (scene != null) glTasks.add(() -> { if (handle != 0) nativeSetEnvironment(handle, scene); });
        }, "betta-home-scene").start();
        startRecenterWatch();

        float[] st = new float[16 * max];
        float[] identity = new float[16];
        android.opengl.Matrix.setIdentityM(identity, 0);
        float[] out = new float[19];
        boolean wasGrabbing = false;
        long lastStickNs = System.nanoTime();
        int downPanel = -1;
        long downTime = 0;
        boolean exitAsked = false;
        float[] scratch = new float[16];
        long profSince = System.nanoTime(), profTex = 0, profNative = 0, profTexMax = 0, profNativeMax = 0;
        int profFrames = 0;
        while (true) {
            Runnable task;
            while ((task = glTasks.poll()) != null) task.run();
            if (stopping && !exitAsked) { nativeRequestExit(handle); exitAsked = true; }
            int dirty = 0;
            long t0 = System.nanoTime();
            for (int i = 0; i < max; i++) {
                Panel p = panels[i];
                if (p == null) { System.arraycopy(identity, 0, st, 16 * i, 16); continue; }
                p.texture.updateTexImage();
                long stamp = p.texture.getTimestamp();
                if (stamp != p.lastStamp) {
                    p.lastStamp = stamp;
                    dirty |= 1 << i;
                    // The matrix only changes with a new frame; no allocation per frame.
                    p.texture.getTransformMatrix(scratch);
                    System.arraycopy(scratch, 0, st, 16 * i, 16);
                }
            }
            long t1 = System.nanoTime();
            boolean alive = nativeFrame(handle, st, out, dirty);
            long t2 = System.nanoTime();
            // Once a second: the Java side of a frame (texture latch, then the touch work after
            // nativeFrame) next to nativeFrame itself, whose own breakdown is the native "prof" line.
            profTex += t1 - t0; profTexMax = Math.max(profTexMax, t1 - t0);
            profNative += t2 - t1; profNativeMax = Math.max(profNativeMax, t2 - t1);
            profFrames++;
            if (t2 - profSince >= 1_000_000_000L) {
                Log.i(TAG, String.format("prof java %d frames: latch %.1f/%.1f nativeFrame %.1f/%.1f (avg/max ms)",
                        profFrames, profTex / 1e6 / profFrames, profTexMax / 1e6,
                        profNative / 1e6 / profFrames, profNativeMax / 1e6));
                profSince = t2;
                profFrames = 0; profTex = profNative = profTexMax = profNativeMax = 0;
            }
            if (!alive) break;

            System.arraycopy(out, 8, stageGrips, 0, 8);
            int hit = (int) out[0];
            boolean down = hit >= 0 && out[3] > 0.5f;
            if (downPanel >= 0 && panels[downPanel] == null) downPanel = -1;  // closed while held
            // A press stays with the panel it started on.
            int target = downPanel >= 0 ? downPanel : hit;
            Panel p = target >= 0 ? panels[target] : null;
            // Moving or resizing a window by its control bar.
            boolean consumed = false;
            boolean grabbing = out[16] > 0.5f;
            boolean grabStart = grabbing && !wasGrabbing;
            wasGrabbing = grabbing;
            if (barDrag != null) {
                // A tile dragged off the universal bar owns the pointer until it lets go.
                consumed = true;
                if (downPanel >= 0) {   // the press that started it is cancelled on the bar
                    Panel dp = panels[downPanel];
                    if (dp != null) touch(dp, MotionEvent.ACTION_CANCEL, out[1] * dp.width, out[2] * dp.height, downTime);
                    downPanel = -1;
                }
                stepBarDrag(out, hit);
            } else if (drag != null) {
                consumed = true;
                // The native side keeps the pointer on the bar and moves the panels
                // in the same frame; here only the release is watched.
                if (drag.byGrip ? !grabbing : !(down && hit == drag.bar.index)) endDrag();
            } else if (grabStart && downPanel < 0 && hit >= 0 && panels[hit] != null
                    && startGripMove(panels[hit])) {
                consumed = true;
            } else if (down && downPanel < 0 && hit >= 0 && panels[hit] != null
                    && panels[hit].owner != null
                    && startDrag(panels[hit], out[1] * panels[hit].width)) {
                consumed = true;
            } else if (down && downPanel < 0 && hit >= 0 && panels[hit] != null
                    && startCornerResize(panels[hit], out[1] * panels[hit].width,
                            out[2] * panels[hit].height)) {
                consumed = true;
            }
            if (!consumed && p != null) {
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
            // The thumbstick on the pointing hand scrolls whatever the pointer is on.
            long nowNs = System.nanoTime();
            float frameDt = (nowNs - lastStickNs) / 1e9f;
            lastStickNs = nowNs;
            if (!consumed && hit >= 0 && panels[hit] != null) {
                float lines = io.github.bubbagum88.questshell.core.StickScroll.lines(out[18], frameDt);
                if (lines != 0f) scroll(panels[hit], out[1] * panels[hit].width, out[2] * panels[hit].height, lines);
            }
            if (out[4] > 0.5f && hit >= 0 && panels[hit] != null) back(panels[hit]);
            if (stopping && exitAsked) SystemClock.sleep(1);
        }
        for (Panel p : panels) if (p != null) closePanel(p);
        root.close();
        main.post(activity::finish);
        current = null;
        nativeDestroy(handle);
        handle = 0;
    }

    /** One mouse-wheel step of {@code lines} (positive: up) at x, y in the panel's pixels. */
    private void scroll(Panel p, float x, float y, float lines) {
        if (p.app != null) {
            root.scroll(p.display.getDisplay().getDisplayId(), x, y, lines);
            return;
        }
        MotionEvent.PointerProperties props = new MotionEvent.PointerProperties();
        props.id = 0;
        props.toolType = MotionEvent.TOOL_TYPE_MOUSE;
        MotionEvent.PointerCoords coords = new MotionEvent.PointerCoords();
        coords.x = x;
        coords.y = y;
        coords.setAxisValue(MotionEvent.AXIS_VSCROLL, lines);
        long now = SystemClock.uptimeMillis();
        MotionEvent ev = MotionEvent.obtain(now, now, MotionEvent.ACTION_SCROLL, 1,
                new MotionEvent.PointerProperties[] {props}, new MotionEvent.PointerCoords[] {coords},
                0, 0, 1f, 1f, 0, 0, android.view.InputDevice.SOURCE_MOUSE, 0);
        main.post(() -> {
            if (p.presentation != null) p.presentation.dispatchScroll(ev);
            else if (p.simple != null) p.simple.dispatchScroll(ev);
            ev.recycle();
        });
    }

    private void touch(Panel p, int action, float x, float y, long downTime) {
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_UP) {
            // One line per press and release, so "clicks don't work" can be told apart from
            // "the click reached the panel and the app ignored it" (grep BettaHome click).
            Log.i(TAG, String.format("click %s panel %d (%s) at %.0f,%.0f",
                    action == MotionEvent.ACTION_DOWN ? "down" : "up", p.index,
                    p.app != null ? p.app : p.key != null ? p.key : p.owner != null ? "bar" : p.keyboard != null ? "keyboard" : "main",
                    x, y));
        }
        if (p.app != null) {
            lastApp = p;
            root.touch(p.display.getDisplay().getDisplayId(), action, x, y, downTime);
            return;
        }
        MotionEvent ev = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, y, 0);
        main.post(() -> {
            if (p.presentation != null) p.presentation.dispatchTouch(ev);
            else if (p.simple != null) p.simple.dispatchTouch(ev);
            else if (p.keyboard != null) p.keyboard.dispatchTouch(ev);
            else if (p.barView != null) p.barView.dispatchTouch(ev);
            ev.recycle();
        });
    }

    /**
     * B / Y on a panel, or the control bar's back: Back in an app window; on the window list it
     * closes the list (stock's app menu closes on Back); nothing on Betta's screen yet.
     */
    private void back(Panel p) {
        if (WINDOW_LIST.equals(p.key)) { closePanel(p); return; }
        if (p.app != null) root.key(p.display.getDisplay().getDisplayId(), KeyEvent.KEYCODE_BACK);
    }
}
