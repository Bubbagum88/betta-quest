package io.github.bubbagum88.questshell.core;

/**
 * Betta's play area: the user traces the floor with a controller, and the
 * trace becomes one closed outline. The trace is painted, filled and
 * outlined exactly as Meta's Guardian does it ({@link GuardianPaint}: a
 * 1.6-inch grid, soft brush, flood fill, marching squares), rewritten from
 * the v50 libguardian.so read (docs/GUARDIAN-REWRITE.md).
 *
 * <p>The brush is two cells wide, so the outline sits about 6 cm outside
 * the traced line, as on stock. The outline is on the floor plane, x and z
 * in metres. Pure logic, no Android ({@code PlayAreaTest}).
 */
public final class PlayArea {
    /** At most this many outline points (what Monado's playspace takes). */
    public static final int MAX_POINTS = Playspace.MAX_POINTS;
    /** Below this the trace is too small to be a play area (1 m x 1 m). */
    public static final float MIN_AREA_M2 = 1.0f;

    private final float[] xs, zs;   // the smooth outline, closed (last point joins the first)

    private PlayArea(float[] xs, float[] zs) {
        this.xs = xs;
        this.zs = zs;
    }

    public int size() { return xs.length; }
    public float x(int i) { return xs[i]; }
    public float z(int i) { return zs[i]; }

    /**
     * Builds the play area from a traced path (floor x, z pairs in metres, in
     * the order drawn). Null when the trace encloses less than
     * {@link #MIN_AREA_M2}: the user should trace again.
     */
    public static PlayArea fromTrace(float[] traceX, float[] traceZ) {
        if (traceX == null || traceZ == null || traceX.length < 3 || traceX.length != traceZ.length) return null;
        // The paint origin is the middle of the trace's bounds, so the
        // 10.4 m grid is used evenly (stock paints round its own origin).
        float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, minZ = Float.MAX_VALUE, maxZ = -Float.MAX_VALUE;
        for (int k = 0; k < traceX.length; k++) {
            minX = Math.min(minX, traceX[k]); maxX = Math.max(maxX, traceX[k]);
            minZ = Math.min(minZ, traceZ[k]); maxZ = Math.max(maxZ, traceZ[k]);
        }
        GuardianPaint paint = new GuardianPaint((minX + maxX) / 2, (minZ + maxZ) / 2);
        for (int k = 0; k < traceX.length; k++) paint.stroke(traceX[k], traceZ[k]);
        paint.stroke(traceX[0], traceZ[0]);   // close the path back to its start
        paint.fill();
        float[][] ring = paint.outline(MAX_POINTS);
        if (ring == null) return null;
        PlayArea a = new PlayArea(ring[0], ring[1]);
        return a.area() < MIN_AREA_M2 ? null : a;
    }

    /** The enclosed area, square metres (shoelace). */
    public float area() {
        double a = 0;
        for (int k = 0; k < xs.length; k++) {
            int m = (k + 1) % xs.length;
            a += (double) xs[k] * zs[m] - (double) xs[m] * zs[k];
        }
        return (float) Math.abs(a / 2);
    }

    /** Whether a floor point is inside the outline (even-odd rule). */
    public boolean contains(float x, float z) {
        boolean in = false;
        for (int k = 0, m = xs.length - 1; k < xs.length; m = k++) {
            if ((zs[k] > z) != (zs[m] > z)
                    && x < (xs[m] - xs[k]) * (z - zs[k]) / (zs[m] - zs[k]) + xs[k]) in = !in;
        }
        return in;
    }

    /** Distance from a floor point to the nearest point of the outline, metres. */
    public float distanceToEdge(float x, float z) {
        double best = Double.MAX_VALUE;
        for (int k = 0; k < xs.length; k++) {
            int m = (k + 1) % xs.length;
            double dx = xs[m] - xs[k], dz = zs[m] - zs[k];
            double len2 = dx * dx + dz * dz;
            double t = len2 == 0 ? 0 : Math.max(0, Math.min(1, ((x - xs[k]) * dx + (z - zs[k]) * dz) / len2));
            double ex = xs[k] + t * dx - x, ez = zs[k] + t * dz - z;
            best = Math.min(best, ex * ex + ez * ez);
        }
        return (float) Math.sqrt(best);
    }
}
