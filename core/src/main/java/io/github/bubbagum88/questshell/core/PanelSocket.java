package io.github.bubbagum88.questshell.core;

import android.os.ParcelFileDescriptor;
import android.util.Log;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Betta's end of the panel socket, written from spec 17 (panel wire
 * protocol). Every command, in both directions, is UTF-8 text ending in one
 * NUL byte; one flush is one write().
 *
 * <p>After the first input from VrShell (and again on each return to the
 * foreground, when VrShell resets #main to 0 x 0) we send #main's bring-up
 * as stock SystemUX does ({@link #startup}), hidden; once the panel's
 * content is drawn ({@link #contentReady}) we show it with
 * {@code loading complete} ({@link #shown}). Stock sends no {@code configure}
 * from a panel service, so neither do we. VrShell sends the next input only
 * after the panel answers the last one (0.15), so every read that carried
 * input is answered with nop.
 *
 * <p>Everything is logged under Betta/PanelSocket: incoming commands (first
 * 60 whole, cut to 300 characters, then one in 500), every sent flush up to
 * 60, then one in 500, and totals on close.
 */
final class PanelSocket implements Runnable {
    private static final String TAG = "Betta/PanelSocket";
    private static final int LOG_FIRST = 100;
    private static final int LOG_EVERY = 500;
    static final String MAIN_LAYER = "#main";

    private final ParcelFileDescriptor descriptor;
    private final int width;
    private final int height;
    private final StereoMode stereo;
    private final Thread thread;
    private final OutputStream out;
    private final boolean visible;
    private volatile boolean stopped;
    private volatile boolean ready;
    private boolean configured;
    private boolean awaitLayerShow;
    private long flushes;

    private final ExecutorService sender = Executors.newSingleThreadExecutor();

    /** Every whole command VrShell sends, on the socket thread. */
    interface Commands {
        void onCommand(String command);
    }

    private Commands commands;

    void setCommands(Commands commands) {
        this.commands = commands;
    }

    private Runnable onLayerConfigured;

    void setOnLayerConfigured(Runnable onLayerConfigured) {
        this.onLayerConfigured = onLayerConfigured;
    }

    PanelSocket(ParcelFileDescriptor descriptor, int width, int height, StereoMode stereoMode) {
        this(descriptor, width, height, stereoMode, true);
    }

    /**
     * {@code visible} false keeps #main hidden ({@code layerVisibility #main
     * 0}): a well-known panel Betta has no screen for yet, so VrShell shows
     * nothing instead of an empty frame.
     */
    PanelSocket(ParcelFileDescriptor descriptor, int width, int height, StereoMode stereo, boolean visible) {
        this.descriptor = descriptor;
        this.visible = visible;
        this.width = width;
        this.height = height;
        this.stereo = stereo != null ? stereo : StereoMode.MONO;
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
        sender.shutdown();
    }

    /**
     * The layer bring-up, as stock SystemUX sends it for each layer (observed
     * on the socket, 2026-12-04): hidden, sized with shape 1, hit-testable,
     * default cursor, untranslated, scale 1. Shown later by {@link #shown()}.
     * Earlier Betta builds sent shape 0, which VrShell logged as "shape: 0",
     * and showed the layer before anything was drawn.
     */
    static String[] startup(int width, int height, StereoMode stereo) {
        return layerStartup(MAIN_LAYER, width, height, 1, stereo);
    }

    static String[] layerStartup(String layer, int width, int height, int shape, StereoMode stereo) {
        final int stereoValue = stereo != null ? stereo.value : StereoMode.MONO.value;
        if (shape == 2) {
            return new String[] {
                    "layerVisibility " + layer + " 0",
                    "layerResize " + layer + " " + width + " " + height + " " + shape + " " + stereoValue,
                    "layerSurfaceGeometryBorderRadius " + layer + " bottom 20",
                    "layerHittestable " + layer + " 1",
                    "layerCursor " + layer + " 1 default",
                    "layerTranslateInPanelSpace " + layer + " 0.000000 0.000000",
                    "layerScaleDensity " + layer + " 1.000000",
                    "cursor 1.0",
                    "nop",
            };
        } else {
            return new String[]{
                    "layerVisibility " + layer + " 0",
                    "layerResize " + layer + " " + width + " " + height + " " + shape + " " + stereoValue,
                    "layerHittestable " + layer + " 1",
                    "layerCursor " + layer + " 1 default",
                    "layerTranslateInPanelSpace " + layer + " 0.000000 0.000000",
                    "layerScaleDensity " + layer + " 1.000000",
                    "cursor 1.0",
                    "nop",
            };
        }
    }

    /** Shows #main once its content is drawn, as stock does. */
    static String[] shown() {
        return new String[] {"layerVisibility " + MAIN_LAYER + " 1", "loading complete", "nop"};
    }

    void sendCommand(String... commands) {
        sender.execute(() -> {
            synchronized (this) {
                if (stopped) return;
                try {
                    String[] withNop = java.util.Arrays.copyOf(commands, commands.length + 1);
                    withNop[commands.length] = "nop";
                    send(withNop);
                } catch (IOException e) {
                    Log.w(TAG, "can't send commands", e);
                }
            }
        });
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

    /**
     * The panel's content is drawn: show #main (now, or right after the
     * bring-up if that hasn't gone out yet). Never for a hidden panel.
     */
    void contentReady() {
        ready = true;
        sender.execute(() -> {
            synchronized (this) {
                if (!configured || !visible || stopped) return;
                try {
                    send(shown());
                } catch (IOException e) {
                    Log.w(TAG, "can't show #main", e);
                }
            }
        });
    }

    private static boolean onlyNop(String... commands) {
        for (String c : commands) {
            if (!"nop".equals(c)) return false;
        }
        return true;
    }

    private synchronized void send(String... commands) throws IOException {
        out.write(frame(commands));
        if (!onlyNop(commands)) {
        // if (flushes <= LOG_FIRST || flushes % LOG_EVERY == 0) {
            flushes++;
            Log.i(TAG, "sent #" + flushes + ": " + String.join(" | ", commands));
        }
    }

    void sendCommand(String command) {
        sender.execute(() -> {
            synchronized (this) {
                if (stopped) return;
                try {
                    send(command, "nop");
                } catch (IOException e) {
                    Log.w(TAG, "can't send command: " + command, e);
                }
            }
        });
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
                        if ((messages <= LOG_FIRST || messages % LOG_EVERY == 0) && !isInput(current)) {
                            Log.i(TAG, "#" + messages + " (" + bytes + " bytes so far): "
                                    + (current.length() > 300 ? current.substring(0, 300) + "..." : current));
                        }
                        if (commands != null) commands.onCommand(current.toString());
                        if (isInput(current)) sawInput = true;
                        if (firstWord(current).equals("foreground")) sawForeground = true;
                        current.setLength(0);
                    } else {
                        if (b >= 0x20 && b < 0x7f) current.append((char) b);
                        else current.append(String.format("\\x%02x", b));
                    }
                }
                if (stopped) break;
                if ((sawInput && !configured) || (sawForeground && configured)) {
                    // First input, or back in the foreground (VrShell resets
                    // #main to 0 x 0 then): send the bring-up first, then let
                    // PanelService attach/draw on the next input read (after
                    // VrShell processes layerResize / ResetSurface).
                    synchronized (this) {
                        configured = true;
                        ready = false;
                        awaitLayerShow = true;
                        send(startup(width, height, stereo));
                    }
                } else if (sawInput) {
                    if (awaitLayerShow) {
                        awaitLayerShow = false;
                        if (onLayerConfigured != null) onLayerConfigured.run();
                    }
                    send("nop");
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
