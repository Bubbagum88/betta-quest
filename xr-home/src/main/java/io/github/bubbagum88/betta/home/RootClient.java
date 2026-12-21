package io.github.bubbagum88.betta.home;

import android.content.Context;
import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import android.os.SystemClock;
import android.util.Log;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Betta's side of {@link RootHelper}. Starts the helper with {@code su} the
 * first time Home opens an app window (Magisk asks once; pick "Forever"),
 * then sends it one line per command. Commands run on one background
 * thread, in order, so the render thread never waits on them.
 */
final class RootClient {
    interface Result { void done(boolean ok); }

    private static final String TAG = HomeRenderer.TAG;
    private final Context context;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private volatile boolean tried, ready;
    private Process process;
    private LocalSocket socket;
    private OutputStream out;
    private BufferedReader in;

    RootClient(Context context) { this.context = context.getApplicationContext(); }

    /**
     * True once `su` has been started; the helper may still be starting
     * (commands queue behind it). False when this headset has no `su`, or
     * a start already failed.
     */
    synchronized boolean ensureStarted() {
        if (tried) return ready || process != null;
        tried = true;
        byte[] b = new byte[16];
        new SecureRandom().nextBytes(b);
        StringBuilder name = new StringBuilder("betta-home-");
        for (byte x : b) name.append(String.format("%02x", x));
        String apk = context.getApplicationInfo().sourceDir;
        String cmd = "CLASSPATH=" + apk + " app_process /system/bin " + RootHelper.class.getName()
                + " " + android.os.Process.myUid() + " " + name;
        try {
            process = Runtime.getRuntime().exec(new String[] {"su", "-c", cmd});
        } catch (Exception e) {
            Log.i(TAG, "no su (" + e + "): app windows open as VrShell windows");
            return false;
        }
        worker.execute(() -> connect(name.toString()));
        return true;
    }

    private void connect(String name) {
        // The Magisk prompt waits for the user, so allow some time.
        long until = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < until) {
            try {
                LocalSocket s = new LocalSocket();
                s.connect(new LocalSocketAddress(name, LocalSocketAddress.Namespace.ABSTRACT));
                socket = s;
                out = s.getOutputStream();
                in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                ready = true;
                Log.i(TAG, "root helper connected");
                return;
            } catch (Exception e) {
                SystemClock.sleep(200);
            }
        }
        Log.w(TAG, "root helper didn't start (root not granted?)");
        stopProcess();
    }

    /** Sends a line; returns the helper's answer ("ok ..." or "err ..."), or null. */
    private String send(String line) {
        if (!ready) return null;
        try {
            out.write((line + "\n").getBytes(StandardCharsets.UTF_8));
            out.flush();
            return in.readLine();
        } catch (Exception e) {
            Log.w(TAG, "root helper gone: " + e);
            ready = false;
            return null;
        }
    }

    void launch(int displayId, String component, Result result) {
        worker.execute(() -> {
            String answer = send("launch " + displayId + " " + component);
            Log.i(TAG, "launch " + component + " on " + displayId + ": " + answer);
            result.done(answer != null && answer.startsWith("ok"));
        });
    }

    /**
     * Starts a whole Intent (data, type, extras) on a display. Fails (result
     * false) when the intent can't be sent: an extra holding a binder or a
     * file descriptor can't be marshalled.
     */
    void launchIntent(int displayId, android.content.Intent intent, Result result) {
        android.os.Parcel parcel = android.os.Parcel.obtain();
        String hex;
        try {
            intent.writeToParcel(parcel, 0);
            byte[] bytes = parcel.marshall();
            StringBuilder sb = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) sb.append(String.format("%02x", b & 0xff));
            hex = sb.toString();
        } catch (RuntimeException e) {
            Log.w(TAG, "can't send " + intent + " to the root helper: " + e);
            result.done(false);
            return;
        } finally {
            parcel.recycle();
        }
        worker.execute(() -> {
            String answer = send("intent " + displayId + " " + hex);
            Log.i(TAG, "launch " + intent + " on " + displayId + ": " + answer);
            result.done(answer != null && answer.startsWith("ok"));
        });
    }

    void touch(int displayId, int action, float x, float y, long downTime) {
        worker.execute(() -> send("touch " + displayId + " " + action + " " + x + " " + y + " " + downTime));
    }

    /** A mouse-wheel scroll of {@code lines} (positive: up) at x, y in the window's pixels. */
    void scroll(int displayId, float x, float y, float lines) {
        worker.execute(() -> send("scroll " + displayId + " " + x + " " + y + " " + lines));
    }

    void key(int displayId, int keyCode) {
        worker.execute(() -> send("key " + displayId + " " + keyCode));
    }

    void text(int displayId, String text) {
        StringBuilder hex = new StringBuilder();
        for (byte b : text.getBytes(StandardCharsets.UTF_8)) hex.append(String.format("%02x", b & 0xff));
        worker.execute(() -> send("text " + displayId + " " + hex));
    }

    /** Closing the socket ends the helper. */
    void close() {
        worker.execute(() -> {
            try { if (socket != null) socket.close(); } catch (Exception ignored) { }
            ready = false;
            stopProcess();
        });
        worker.shutdown();
    }

    private void stopProcess() {
        if (process != null) process.destroy();
        process = null;
    }
}
