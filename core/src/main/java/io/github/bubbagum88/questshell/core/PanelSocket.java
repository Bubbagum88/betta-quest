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
 * <p>After the first input from VrShell we send once
 * {@code configure 3 w h 0 0 0}, {@code layerResize #main w h 0 0} and
 * {@code layerVisibility #main 1}. On the headset (0.14) VrShell accepted all
 * three and sized #main, but closed the panel with "Unknown Command" on
 * {@code commitFrame}, so no {@code commitFrame}: Android draws a
 * reprojected panel's surface. The configure fields after w and h are
 * unknown; 0 is a guess.
 *
 * <p>0.15 on the headset: VrShell sends the next input only after the panel
 * answers the last one (after our one reply it stopped, and declared the
 * panel hung 900 frames later), and it resets #main to 0 x 0 each time the
 * panel comes back to the foreground. So 0.16 answers every read that
 * carried input with {@code layerVisibility #main 1} (a command VrShell
 * accepts; whether a lighter one exists is open), and re-sends the layer
 * size and visibility on {@code foreground}.
 *
 * <p>Everything is logged under Betta/PanelSocket: incoming commands (first
 * 60 whole, cut to 300 characters, then one in 500), every sent flush up to
 * 60, then one in 500, and totals on close.
 */
final class PanelSocket implements Runnable {
    private static final String TAG = "Betta/PanelSocket";
    private static final int LOG_FIRST = 60;
    private static final int LOG_EVERY = 500;
    private static final int MAX_CHARS = 4096;
    static final String MAIN_LAYER = "#main";

    private final ParcelFileDescriptor descriptor;
    private final int width;
    private final int height;
    private final Thread thread;
    private final OutputStream out;
    private final String inputReply;
    private final boolean visible;
    private volatile boolean stopped;
    private boolean configured;
    private long flushes;

    /** Every whole command VrShell sends, on the socket thread. */
    interface Commands {
        void onCommand(String command);
    }

    private Commands commands;

    void setCommands(Commands commands) {
        this.commands = commands;
    }

    PanelSocket(ParcelFileDescriptor descriptor, int width, int height) {
        this(descriptor, width, height, true);
    }

    /**
     * {@code visible} false keeps #main hidden ({@code layerVisibility #main
     * 0}): a well-known panel Betta has no screen for yet, so VrShell shows
     * nothing instead of an empty frame.
     */
    PanelSocket(ParcelFileDescriptor descriptor, int width, int height, boolean visible) {
        this.descriptor = descriptor;
        this.visible = visible;
        this.width = width;
        this.height = height;
        out = new FileOutputStream(descriptor.getFileDescriptor());
        inputReply = inputReply(systemProperty("debug.betta.panel_ack", "wait"));
        Log.i(TAG, "input reply: " + inputReply);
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

    /** The layer commands, re-sent whenever the panel returns to the foreground. */
    static String[] layer(int width, int height) {
        return layer(width, height, true);
    }

    static String[] layer(int width, int height, boolean visible) {
        return new String[] {
                "layerResize " + MAIN_LAYER + " " + width + " " + height + " 0 0",
                "layerVisibility " + MAIN_LAYER + (visible ? " 1" : " 0"),
        };
    }

    /**
     * The answer to a read that carried input: keeps VrShell sending input.
     * {@code layerVisibility #main 1} works (0.16). 0.19 tries
     * {@code layerWaitForUpdate #main} by default, the panel-library word for
     * "a new frame is coming" (spec 17), in case VrShell only latches #main's
     * new frames after it: on the headset the window drew into #main's
     * surface, yet #main showed an empty frame. Chosen with
     * {@code debug.betta.panel_ack} = {@code wait} (default) or
     * {@code visibility}.
     */
    static String inputReply(String ack) {
        return "visibility".equals(ack)
                ? "layerVisibility " + MAIN_LAYER + " 1"
                : "layerWaitForUpdate " + MAIN_LAYER;
    }

    private static String systemProperty(String name, String fallback) {
        try {
            Object value = Class.forName("android.os.SystemProperties")
                    .getMethod("get", String.class, String.class)
                    .invoke(null, name, fallback);
            String text = String.valueOf(value);
            return text.isEmpty() ? fallback : text;
        } catch (ReflectiveOperationException e) {
            return fallback;
        }
    }

    /** The startup commands of spec 17, in order. */
    static String[] startup(int width, int height) {
        return startup(width, height, true);
    }

    static String[] startup(int width, int height, boolean visible) {
        String[] layer = layer(width, height, visible);
        return new String[] {"configure 3 " + width + " " + height + " 0 0 0", layer[0], layer[1]};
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
                boolean sawForeground = false;
                for (int i = 0; i < n; i++) {
                    int b = buffer[i] & 0xff;
                    if (b == 0) {
                        messages++;
                        if (messages <= LOG_FIRST || messages % LOG_EVERY == 0) {
                            Log.i(TAG, "#" + messages + " (" + bytes + " bytes so far): "
                                    + (current.length() > 300 ? current.substring(0, 300) + "..." : current));
                        }
                        if (commands != null) commands.onCommand(current.toString());
                        if (isInput(current)) sawInput = true;
                        if (firstWord(current).equals("foreground")) sawForeground = true;
                        current.setLength(0);
                    } else if (current.length() < MAX_CHARS) {
                        if (b >= 0x20 && b < 0x7f) current.append((char) b);
                        else current.append(String.format("\\x%02x", b));
                    }
                }
                if (stopped) break;
                if (sawInput && !configured) {
                    configured = true;
                    send(startup(width, height, visible));
                } else if (sawForeground && configured) {
                    send(layer(width, height, visible));
                } else if (sawInput) {
                    send(inputReply);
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
