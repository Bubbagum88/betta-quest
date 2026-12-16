package io.github.bubbagum88.questshell.core;

/**
 * Monado's hold-to-recenter state, read from its playspace status file
 * (/dev/q1track/playspace, monado-quest1 drop20): {@code recenter_hold F}
 * goes 0..1 while the Oculus button is held, {@code recenter_seq N} counts
 * completed recenters. Betta Home draws the ring from it. Pure, for tests.
 */
public final class RecenterSignal {
    /** Hold progress 0..1 (0 when absent or unreadable). */
    public final float hold;
    /** Completed recenters so far, or -1 when the file has no such line. */
    public final long seq;

    RecenterSignal(float hold, long seq) {
        this.hold = hold;
        this.seq = seq;
    }

    public static RecenterSignal parse(String text) {
        float hold = 0;
        long seq = -1;
        if (text != null) {
            for (String line : text.split("\n")) {
                String[] f = line.trim().split("\\s+");
                if (f.length != 2) continue;
                try {
                    if (f[0].equals("recenter_hold")) {
                        float v = Float.parseFloat(f[1]);
                        hold = Float.isNaN(v) ? 0 : Math.max(0, Math.min(1, v));
                    } else if (f[0].equals("recenter_seq")) {
                        seq = Long.parseLong(f[1]);
                    }
                } catch (NumberFormatException ignored) {
                    // a half-written line: keep the default
                }
            }
        }
        return new RecenterSignal(hold, seq);
    }

    /** True when {@code now} reports a recenter that {@code before} had not (both read from the file). */
    public static boolean completed(RecenterSignal before, RecenterSignal now) {
        return before != null && before.seq >= 0 && now.seq > before.seq;
    }
}
