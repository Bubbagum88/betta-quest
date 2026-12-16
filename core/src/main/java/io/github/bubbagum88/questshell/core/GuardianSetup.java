package io.github.bubbagum88.questshell.core;

/**
 * Betta's play-area setup on LineageOS, as a pure state machine: set the
 * floor, trace the boundary, confirm. The flow follows Guardian on Meta's
 * OS (spec 45; guardian-boundary spec: touch the floor, draw the outline,
 * confirm or redo), written in our own code. Monado keeps the result
 * ({@link Playspace}); this class only decides what to send.
 *
 * <p>All positions are a controller's grip in STAGE, in metres.
 */
public final class GuardianSetup {
    public enum Step { FLOOR, TRACE, TRACING, CONFIRM, DONE }

    /**
     * How far the grip sits above the floor when the controller touches it.
     * INFERRED, not measured: the grip pose is in the handle, a few
     * centimetres above the ring's lowest edge. Check on a headset.
     */
    public static final float GRIP_ABOVE_FLOOR_M = 0.05f;
    /** Trace samples closer than this to the last kept one are skipped. */
    public static final float SAMPLE_SPACING_M = 0.05f;
    /** A trace may hold at most this many samples (about 100 m of walking). */
    public static final int MAX_SAMPLES = 2000;

    private Step step = Step.FLOOR;
    private float[] xs = new float[64], zs = new float[64];
    private int n;
    private PlayArea area;

    public Step step() { return step; }

    /** The traced outline once the trace is finished, else null. */
    public PlayArea area() { return area; }

    public int samples() { return n; }

    /**
     * The controller is touching the floor at grip height y. Returns the
     * floor command to send, or null when y is unusable. Moves on to TRACE.
     */
    public String touchFloor(float gripY) {
        String line = Playspace.floor(gripY - GRIP_ABOVE_FLOOR_M);
        if (line != null) step = Step.TRACE;
        return line;
    }

    /** Start (or restart) tracing. Allowed once the floor is set. */
    public boolean startTrace() {
        if (step == Step.FLOOR) return false;
        n = 0;
        area = null;
        step = Step.TRACING;
        return true;
    }

    /** One controller position while tracing. Returns true when kept. */
    public boolean sample(float x, float z) {
        if (step != Step.TRACING || n >= MAX_SAMPLES) return false;
        if (Float.isNaN(x) || Float.isNaN(z)) return false;
        if (n > 0) {
            float dx = x - xs[n - 1], dz = z - zs[n - 1];
            if (dx * dx + dz * dz < SAMPLE_SPACING_M * SAMPLE_SPACING_M) return false;
        }
        if (n == xs.length) {
            xs = java.util.Arrays.copyOf(xs, n * 2);
            zs = java.util.Arrays.copyOf(zs, n * 2);
        }
        xs[n] = x;
        zs[n] = z;
        n++;
        return true;
    }

    /**
     * End the trace. On success the step is CONFIRM and {@link #area()} is
     * set; when the trace is too small or not a loop, it stays at TRACE and
     * returns false (the user traces again).
     */
    public boolean finishTrace() {
        if (step != Step.TRACING) return false;
        PlayArea a = PlayArea.fromTrace(java.util.Arrays.copyOf(xs, n), java.util.Arrays.copyOf(zs, n));
        if (a == null) { step = Step.TRACE; return false; }
        area = a;
        step = Step.CONFIRM;
        return true;
    }

    /** The boundary command for the confirmed outline; moves to DONE. Null unless at CONFIRM. */
    public String confirm() {
        if (step != Step.CONFIRM || area == null) return null;
        String line = Playspace.boundary(area);
        if (line != null) step = Step.DONE;
        return line;
    }

    /** "Redo": back to tracing, keeping the floor. */
    public void redo() {
        if (step != Step.FLOOR) { step = Step.TRACE; n = 0; area = null; }
    }

    /**
     * True when Monado's status shows what was sent: the floor once the
     * floor step is done, and a boundary once confirmed.
     */
    public boolean applied(Playspace.Status s) {
        if (s == null) return false;
        if (step == Step.FLOOR) return true;
        if (!s.floorSet) return false;
        return step != Step.DONE || s.hasBoundary();
    }
}
