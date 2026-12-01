package io.github.bubbagum88.questshell.core;

import android.os.ParcelFileDescriptor;
import android.util.Log;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Diagnostic: reads what VrShell sends on the panel socket and logs it, so
 * the socket never fills up (VrShell closed the panel after "Failed to send
 * input for 900 frames") and so the panel protocol spec gets real traffic.
 * Sends nothing: the protocol is not specced yet.
 *
 * <p>Messages are split on NUL bytes. The first 60 are logged whole (cut to
 * 300 characters), then one in 500, with a running count. Binary bytes are
 * shown as {@code \xNN}.
 */
final class PanelSocketLog implements Runnable {
    private static final String TAG = "Betta/PanelSocket";
    private static final int LOG_FIRST = 60;
    private static final int LOG_EVERY = 500;
    private static final int MAX_CHARS = 300;

    private final ParcelFileDescriptor descriptor;
    private final Thread thread;
    private volatile boolean stopped;

    PanelSocketLog(ParcelFileDescriptor descriptor) {
        this.descriptor = descriptor;
        thread = new Thread(this, "betta-panel-socket");
        thread.setDaemon(true);
    }

    void start() {
        thread.start();
    }

    /** Stops logging; the caller closes the descriptor, which ends the read. */
    void stop() {
        stopped = true;
    }

    @Override
    public void run() {
        long messages = 0;
        long bytes = 0;
        StringBuilder current = new StringBuilder();
        byte[] buffer = new byte[8192];
        try (InputStream in = new FileInputStream(descriptor.getFileDescriptor())) {
            int n;
            while (!stopped && (n = in.read(buffer)) > 0) {
                bytes += n;
                for (int i = 0; i < n; i++) {
                    int b = buffer[i] & 0xff;
                    if (b == 0) {
                        messages++;
                        if (messages <= LOG_FIRST || messages % LOG_EVERY == 0) {
                            Log.i(TAG, "#" + messages + " (" + bytes + " bytes so far): " + current);
                        }
                        current.setLength(0);
                    } else if (current.length() < MAX_CHARS) {
                        if (b >= 0x20 && b < 0x7f) current.append((char) b);
                        else current.append(String.format("\\x%02x", b));
                    }
                }
            }
            Log.i(TAG, "socket closed after " + messages + " messages, " + bytes + " bytes");
        } catch (IOException e) {
            if (!stopped) Log.w(TAG, "socket read failed after " + messages + " messages", e);
        }
    }
}
