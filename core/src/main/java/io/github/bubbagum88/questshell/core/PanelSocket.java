package io.github.bubbagum88.questshell.core;

import android.os.ParcelFileDescriptor;
import android.util.Log;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Betta's end of the panel socket, written from spec 17 (panel wire
 * protocol). Every command, in both directions, is UTF-8 text ending in one
 * NUL byte; one flush is one write().
 *
 * <p>Trial 0.14 (spec 17, "The minimum a live panel must send"): after the
 * first input from VrShell we send once {@code configure 3 w h 0 0 0},
 * {@code layerResize #main w h 0 0} and {@code layerVisibility #main 1}, and
 * we answer every read that carried input with {@code commitFrame}. The
 * configure fields after w and h are unknown; 0 is a guess to test.
 *
 * <p>Everything is logged under Betta/PanelSocket: incoming commands (first
 * 60 whole, cut to 300 characters, then one in 500), every sent flush up to
 * 60, then one in 500, and totals on close.
 */
final class PanelSocket implements Runnable {
    private static final String TAG = "Betta/PanelSocket";
    private static final int LOG_FIRST = 60;
    private static final int LOG_EVERY = 500;
    private static final int MAX_CHARS = 300;
    static final String MAIN_LAYER = "#main";

    private final ParcelFileDescriptor descriptor;
    private final int width;
    private final int height;
    private final Thread thread;
    private final OutputStream out;
    private volatile boolean stopped;
    private boolean configured;
    private long flushes;

    PanelSocket(ParcelFileDescriptor descriptor, int width, int height) {
        this.descriptor = descriptor;
        this.width = width;
        this.height = height;
        out = new FileOutputStream(descriptor.getFileDescriptor());
        thread = new Thread(this, "betta-panel-socket");
        thread.setDaemon(true);
    }

    void start() {
        thread.start();
    }

    /** Stops the session; the caller closes the descriptor, which ends the read. */
    void stop() {
        stopped = true;
    }

    /** The startup commands of spec 17, in order. */
    static String[] startup(int width, int height) {
        return new String[] {
                "configure 3 " + width + " " + height + " 0 0 0",
                "layerResize " + MAIN_LAYER + " " + width + " " + height + " 0 0",
                "layerVisibility " + MAIN_LAYER + " 1",
        };
    }

    /** NUL-terminates each command and joins them into one flush. */
    static byte[] frame(String... commands) {
        StringBuilder all = new StringBuilder();
        for (String command : commands) all.append(command).append('\0');
        return all.toString().getBytes(StandardCharsets.UTF_8);
    }

    /** True for the incoming words that carry input (spec 17, incoming kinds). */
    static boolean isInput(CharSequence command) {
        String word = firstWord(command);
        return word.equals("inputFrame") || word.equals("input")
                || word.equals("layeredInput") || word.equals("universalInput");
    }

    static String firstWord(CharSequence command) {
        String text = command.toString();
        int space = text.indexOf(' ');
        return space < 0 ? text : text.substring(0, space);
    }

    private void send(String... commands) throws IOException {
        out.write(frame(commands));
        flushes++;
        if (flushes <= LOG_FIRST || flushes % LOG_EVERY == 0) {
            Log.i(TAG, "sent #" + flushes + ": " + String.join(" | ", commands));
        }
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
                boolean sawInput = false;
                for (int i = 0; i < n; i++) {
                    int b = buffer[i] & 0xff;
                    if (b == 0) {
                        messages++;
                        if (messages <= LOG_FIRST || messages % LOG_EVERY == 0) {
                            Log.i(TAG, "#" + messages + " (" + bytes + " bytes so far): " + current);
                        }
                        if (isInput(current)) sawInput = true;
                        current.setLength(0);
                    } else if (current.length() < MAX_CHARS) {
                        if (b >= 0x20 && b < 0x7f) current.append((char) b);
                        else current.append(String.format("\\x%02x", b));
                    }
                }
                if (sawInput && !stopped) {
                    if (!configured) {
                        configured = true;
                        send(startup(width, height));
                    }
                    send("commitFrame");
                }
            }
            Log.i(TAG, "socket closed after " + messages + " messages in, " + bytes
                    + " bytes; " + flushes + " flushes out");
        } catch (IOException e) {
            if (!stopped) {
                Log.w(TAG, "socket failed after " + messages + " messages in, "
                        + flushes + " flushes out", e);
            }
        }
    }
}
