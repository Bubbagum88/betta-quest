package io.github.bubbagum88.questshell.core;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.ParcelFileDescriptor;
import android.os.RemoteException;
import android.text.TextUtils;
import android.util.Log;
import android.view.Surface;

import java.io.IOException;
import java.util.Map;

/**
 * The panel-activity side of VrShell's panel contract (spec 11, quest1-DECOMP
 * research/shell/specs/11-panel-hosting.md). Written from that spec only.
 *
 * <p>When VrShell opens an activity as a panel, the launch intent carries a
 * bundle with VrShell's messenger. We answer with message 0 holding our own
 * messenger; VrShell then sends message 2 (the socket descriptor, surfaces
 * and the launch environment) and, for a few panels, message 3 (a token).
 *
 * <p>The panel draws into {@code panelSurface} (#main) itself; see
 * {@link PanelSurfaceDrawer}. We keep the descriptor open and log what
 * arrives (spec 11, headset check 4).
 * The socket itself is {@link PanelSocket} (spec 17, tag Betta/PanelSocket).
 */
public final class PanelLink {
    private static final String TAG = "Betta/Panel";
    private static final String VRSHELL = "com.oculus.vrshell";

    // Names from spec 11.
    static final String EXTRA_MESSENGER_BUNDLE = "panelMessengerBundle";
    static final String KEY_SHELL_MESSENGER = "panelMessenger";
    static final String KEY_OUR_MESSENGER = "messenger";
    static final String KEY_DESCRIPTOR = "panelServicePFD";
    static final String KEY_SURFACE = "panelSurface";
    static final String KEY_ENVIRONMENT = "panelBundle";
    /** Betta's panel size when VrShell doesn't give one (the manifest's layout). */
    public static final int DEFAULT_WIDTH = 1024;
    public static final int DEFAULT_HEIGHT = 640;

    static final int MSG_HELLO = 0;
    static final int MSG_SESSION = 2;
    static final int MSG_TOKEN = 3;

    /** Told on the main thread when VrShell hands over #main's surface. */
    public interface Listener {
        void onMainSurface(Surface surface, PanelEnvironment environment);

        /** VrShell has processed #main's layerResize; attach the surface and draw. */
        default void onLayerConfigured() {}

        /** A command from VrShell (for example inputFrame), on the main thread. */
        default void onCommand(String command) {}

        default void onExtraSurfaces(Map<String, Surface> surfaces, PanelEnvironment environment) {}
    }

    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private final Messenger ours;
    private Listener listener;
    private Surface mainSurface;
    private final Map<String, Surface> extraSurfaces = new java.util.HashMap<>();
    private final int shellUid;
    private ParcelFileDescriptor descriptor;
    private PanelSocket socket;
    private boolean mainVisible = true;
    private boolean contentReady;
    private PanelEnvironment environment;
    private boolean linked;
    private int defaultWidth = DEFAULT_WIDTH;
    private int defaultHeight = DEFAULT_HEIGHT;
    private StereoMode mainStereo;

    public void setDefaultSize(int width, int height) {
        defaultWidth = width;
        defaultHeight = height;
    }

    public PanelLink(Context context) {
        ours = new Messenger(new Handler(Looper.getMainLooper(), this::onMessage));
        shellUid = uidOf(context, VRSHELL);
    }

    public void sendCommand(String... commands) {
        if (socket != null) socket.sendCommand(commands);
    }

    public void configureLayer(String layer, int width, int height, int shape, StereoMode stereo) {
        sendCommand(PanelSocket.layerStartup(layer, width, height, shape, stereo));
    }

    public void showLayer(String layer) {
        sendCommand("layerVisibility " + layer + " 1", "loading complete");
    }

    public void hideLayer(String layer) {
        sendCommand("layerVisibility " + layer + " 0");
    }

    private static int uidOf(Context context, String pkg) {
        try {
            return context.getPackageManager().getPackageUid(pkg, 0);
        } catch (PackageManager.NameNotFoundException e) {
            return -1;
        }
    }

    /** True if VrShell started this activity as a panel. */
    public static boolean isPanelLaunch(Intent intent) {
        return intent != null && intent.getBundleExtra(EXTRA_MESSENGER_BUNDLE) != null;
    }

    /**
     * Sends message 0 to VrShell. Returns false (and logs why) when the
     * intent is not a panel launch or VrShell's messenger is missing.
     */
    public boolean connect(Intent intent) {
        Bundle holder = intent == null ? null : intent.getBundleExtra(EXTRA_MESSENGER_BUNDLE);
        IBinder shellBinder = holder == null ? null : holder.getBinder(KEY_SHELL_MESSENGER);
        if (shellBinder == null) {
            Log.i(TAG, "not a panel launch (no " + KEY_SHELL_MESSENGER + "): staying a 2D window");
            return false;
        }
        Message hello = Message.obtain(null, MSG_HELLO);
        Bundle data = new Bundle();
        data.putBinder(KEY_OUR_MESSENGER, ours.getBinder());
        hello.setData(data);
        try {
            new Messenger(shellBinder).send(hello);
            linked = true;
            Log.i(TAG, "sent message 0 to VrShell");
            return true;
        } catch (RemoteException e) {
            Log.w(TAG, "VrShell's messenger is gone", e);
            return false;
        }
    }

    /**
     * Our messenger's binder. A panel service returns it from onBind: VrShell
     * takes it as the panel's messenger and sends message 2 to it (spec 11).
     */
    public IBinder binder() {
        linked = true;
        return ours.getBinder();
    }

    public void sendCommand(String command) {
        if (socket != null) socket.sendCommand(command);
    }

    /**
     * Whether #main is shown. False for a panel Betta draws nothing in yet:
     * VrShell then keeps the layer hidden rather than showing an empty frame.
     * Takes effect from the next session (message 2).
     */
    public void setMainVisible(boolean visible) {
        mainVisible = visible;
    }

    /**
     * The panel's content is drawn into #main: VrShell may show it now
     * ({@code layerVisibility #main 1 | loading complete}).
     */
    public void contentReady() {
        contentReady = true;
        if (socket != null) socket.contentReady();
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public boolean isLinked() {
        return linked;
    }

    /** The launch environment from message 2, or null before it arrives. */
    public PanelEnvironment environment() {
        return environment;
    }

    /** Closes our end of the socket. Call from onDestroy. */
    public void close() {
        if (mainSurface != null) {
            mainSurface.release();
            mainSurface = null;
        }
        for (Surface s : extraSurfaces.values()) s.release();
        extraSurfaces.clear();
        if (socket != null) {
            socket.stop();
            socket = null;
        }
        if (descriptor != null) {
            try {
                descriptor.close();
            } catch (IOException ignored) {
                // Already closed by the other side.
            }
            descriptor = null;
        }
        linked = false;
    }

    private boolean onMessage(Message msg) {
        // Only VrShell may talk to us (spec 11, "The panel's side").
        if (shellUid == -1 || msg.sendingUid != shellUid) {
            Log.w(TAG, "message " + msg.what + " from uid " + msg.sendingUid
                    + ", not VrShell (" + shellUid + "): dropped");
            closeDescriptorIn(msg);
            return true;
        }
        switch (msg.what) {
            case MSG_SESSION:
                onSession(msg.getData(), msg.sendingUid);
                return true;
            case MSG_TOKEN:
                Log.i(TAG, "message 3 (token) from uid " + msg.sendingUid + ": not used");
                return true;
            default:
                Log.i(TAG, "message " + msg.what + " from uid " + msg.sendingUid + ": ignored");
                return true;
        }
    }

    /** A refused message 2 still carries a descriptor: close it, don't leak it. */
    private static void closeDescriptorIn(Message msg) {
        Bundle data = msg.getData();
        if (data == null) return;
        Object pfd = data.get(KEY_DESCRIPTOR);
        if (pfd instanceof ParcelFileDescriptor) {
            try {
                ((ParcelFileDescriptor) pfd).close();
            } catch (IOException ignored) {
                // Nothing to do.
            }
        }
    }

    private void onSession(Bundle data, int uid) {
        if (data == null) {
            Log.w(TAG, "message 2 with no data");
            return;
        }
        data.setClassLoader(Surface.class.getClassLoader());
        Log.i(TAG, "message 2 from uid " + uid + ", keys " + TextUtils.join(",", data.keySet()));
        // The environment first: the socket needs the panel's size.
        Bundle env = data.getBundle(KEY_ENVIRONMENT);
        if (env != null) {
            environment = PanelEnvironment.from(env);
            Log.i(TAG, "environment " + TextUtils.join(",", env.keySet()) + " -> " + environment);
        }
        ParcelFileDescriptor pfd = data.getParcelable(KEY_DESCRIPTOR);
        if (pfd != null) {
            close();
            descriptor = pfd;
            linked = true;
            // A panel service gets no panelActivityWidthPx/HeightPx: VrShell
            // rejects "configure 3 0 0 0 0 0" (Bad Command Argument, headset
            // 0.21), so fall back to Betta's panel size.
            int width = environment != null && environment.widthPx > 0 ? environment.widthPx : defaultWidth;
            int height = environment != null && environment.heightPx > 0 ? environment.heightPx : defaultHeight;
            // A new session: #main shows once the listener has drawn into it again.
            contentReady = false;
            socket = new PanelSocket(pfd, width, height, mainStereo, mainVisible);
            socket.setCommands(command -> mainHandler.post(() -> {
                if (listener != null) listener.onCommand(command);
            }));
            socket.setOnLayerConfigured(() -> mainHandler.post(() -> {
                if (listener != null) listener.onLayerConfigured();
            }));
            socket.start();
        }
        for (String key : data.keySet()) {
            if (!key.startsWith(KEY_SURFACE)) continue;
            Object surface = data.getParcelable(key);
            Log.i(TAG, "surface " + key + ": " + surface);
            if (!(surface instanceof Surface)) continue;
            // panelSurface is #main, the layer VrShell shows: the panel draws
            // into it (on the headset, Android's own drawing of a reprojected
            // activity never reached it). Extra layers are not used yet.
            if (key.equals(KEY_SURFACE)) {
                mainSurface = (Surface) surface;
            } else if (key.startsWith(KEY_SURFACE + ":")) {
                extraSurfaces.put(key.substring((KEY_SURFACE + ":").length()), (Surface) surface);
            } else {
                ((Surface) surface).release();
            }
        }
        if (mainSurface != null && listener != null) {
            listener.onMainSurface(mainSurface, environment);
        }
        if (!extraSurfaces.isEmpty() && listener != null) {
            listener.onExtraSurfaces(java.util.Collections.unmodifiableMap(extraSurfaces), environment);
        }
    }

    public void setMainStereo(StereoMode stereo) {
        mainStereo = stereo;
    }
}
