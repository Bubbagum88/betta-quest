package io.github.bubbagum88.questshell.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The Guardian paint grid: how a traced floor path becomes a boundary
 * outline. Rewritten from the behaviour read in Meta's v50 libguardian.so
 * (Guardian 50.0.0.198.257, code 455911167), function by function, in our
 * own code. Source rows: /mnt/project-files/guardian-env-rewrite/
 * checklist-s1-geometry-storage-part00.md rows 41-42 and -part01.md rows
 * 20-27, 40-45; checklist-s4-other-part02.md (brush). See
 * docs/GUARDIAN-REWRITE.md.
 *
 * <p>Steps, as stock does them (read):
 * <ol>
 *   <li>Grid: 256 x 256 cells of 1.6 inch (0.04064 m); the paint origin is
 *       cell 128. Cell = floor(m / 0.04064) + 128, clamped to [3, 252].
 *   <li>Paint: each sample paints a 5 x 5 soft brush, 255 within one cell of
 *       the sample, falling linearly to 0 at two cells; a cell only grows.
 *       Between samples the stroke is filled in small steps.
 *   <li>Fill: a cell is a wall when its value is above 32. The outside is
 *       flood-filled (4-connected) from beyond the painted bounds; every
 *       cell the fill did not reach is set to 255 (inside).
 *   <li>Outline: marching squares over the cell values / 255 at level 0.5
 *       (the level is INFERRED: stock keeps it in a constant the decompile
 *       does not print), the grid's outer ring counting as 0 so every loop
 *       closes. Crossings are interpolated along cell sides.
 *   <li>Rings: segments are joined end to end into closed rings. Stock keeps
 *       every ring; Betta uses the ring with the largest area.
 *   <li>Winding: the ring is turned so its shoelace sum over (x, z) is
 *       positive (stock reverses when the sum is negative).
 *   <li>Simplify: stock simplifies the ring (Douglas-Peucker is INFERRED,
 *       its core was not decompiled). Betta uses Douglas-Peucker with
 *       {@link #SIMPLIFY_M}, raised until the ring fits the point limit.
 * </ol>
 * Pure logic ({@code GuardianPaintTest}).
 */
public final class GuardianPaint {
    /** Grid size, cells (read). */
    public static final int GRID = 256;
    /** Cell size: 1.6 inch (read: m * 3.28084 * 12 / 1.6). */
    public static final float CELL_M = 0.04064f;
    /** The paint origin's cell (read). */
    public static final int ORIGIN_CELL = 128;
    /** Painted samples are clamped to [MIN_CELL, MAX_CELL] (read). */
    public static final int MIN_CELL = 3, MAX_CELL = 252;
    /** A cell above this value is a wall to the flood fill (read). */
    public static final int WALL = 32;
    /** Marching-squares level (INFERRED, see class comment). */
    public static final float ISO = 0.5f;
    /** Betta's first simplify tolerance, metres. */
    public static final float SIMPLIFY_M = 0.01f;

    private final byte[] cells = new byte[GRID * GRID];
    private final float originX, originZ;
    private int minX = GRID, maxX = -1, minY = GRID, maxY = -1;
    private boolean painted;
    private float lastX = Float.NaN, lastZ = Float.NaN;

    /** A grid whose cell 128,128 is at floor point (originX, originZ). */
    public GuardianPaint(float originX, float originZ) {
        this.originX = originX;
        this.originZ = originZ;
    }

    /** Whether any cell has been painted. */
    public boolean painted() { return painted; }

    /** Cell value 0..255 (for tests and drawing). */
    public int cell(int x, int y) { return cells[y * GRID + x] & 0xff; }

    /** Fractional cell coordinate of a floor coordinate (relative to the origin). */
    static float toCell(float m) { return m / CELL_M + ORIGIN_CELL; }

    static float toMetres(float cell) { return (cell - ORIGIN_CELL) * CELL_M; }

    /**
     * Paints the stroke from the last sample to (x, z), or one dab for the
     * first sample. Returns true when a cell changed.
     */
    public boolean stroke(float x, float z) {
        if (Float.isNaN(x) || Float.isNaN(z) || Float.isInfinite(x) || Float.isInfinite(z)) return false;
        boolean changed = false;
        float cx = toCell(x - originX), cy = toCell(z - originZ);
        if (Float.isNaN(lastX)) {
            changed = dab(cx, cy);
        } else {
            float lx = toCell(lastX - originX), ly = toCell(lastZ - originZ);
            float len = (float) Math.hypot(cx - lx, cy - ly);
            // Half-cell steps; stock clamps its step count to [1, 100).
            int steps = Math.max(1, (int) Math.ceil(len * 2));
            for (int s = 1; s <= steps; s++) {
                float t = (float) s / steps;
                changed |= dab(lx + (cx - lx) * t, ly + (cy - ly) * t);
            }
        }
        lastX = x;
        lastZ = z;
        return changed;
    }

    /** Ends the current stroke (the next sample starts a new dab). */
    public void lift() { lastX = Float.NaN; lastZ = Float.NaN; }

    /** The 5 x 5 soft brush at a fractional cell (read). */
    private boolean dab(float fx, float fy) {
        fx = Math.max(MIN_CELL, Math.min(MAX_CELL, fx));
        fy = Math.max(MIN_CELL, Math.min(MAX_CELL, fy));
        int ix = Math.round(fx), iy = Math.round(fy);
        boolean changed = false;
        for (int y = iy - 2; y <= iy + 2; y++) {
            for (int x = ix - 2; x <= ix + 2; x++) {
                float d = (float) Math.hypot(x - fx, y - fy);
                int v = d <= 1f ? 255 : d >= 2f ? 0 : Math.round(255f * (2f - d));
                int idx = y * GRID + x;
                if (v > (cells[idx] & 0xff)) {
                    cells[idx] = (byte) v;
                    changed = true;
                    minX = Math.min(minX, x); maxX = Math.max(maxX, x);
                    minY = Math.min(minY, y); maxY = Math.max(maxY, y);
                }
            }
        }
        painted |= changed;
        return changed;
    }

    /**
     * Fills the inside: flood the outside from one cell beyond the painted
     * bounds (4-connected, walls are cells above {@link #WALL}); every cell
     * inside the bounds the flood did not reach becomes 255. Returns the
     * number of cells filled.
     */
    public int fill() {
        if (!painted) return 0;
        int x0 = Math.max(0, minX - 1), x1 = Math.min(GRID - 1, maxX + 1);
        int y0 = Math.max(0, minY - 1), y1 = Math.min(GRID - 1, maxY + 1);
        int w = x1 - x0 + 1, h = y1 - y0 + 1;
        boolean[] out = new boolean[w * h];
        int[] stack = new int[w * h];
        int sp = 0;
        // Seed every border cell of the box that is not a wall (stock seeds
        // one cell left of the bounds; seeding the whole ring also reaches
        // pockets a single seed would miss behind a stray stroke).
        for (int x = x0; x <= x1; x++) { sp = seed(out, stack, sp, x, y0, x0, y0, w); sp = seed(out, stack, sp, x, y1, x0, y0, w); }
        for (int y = y0; y <= y1; y++) { sp = seed(out, stack, sp, x0, y, x0, y0, w); sp = seed(out, stack, sp, x1, y, x0, y0, w); }
        while (sp > 0) {
            int i = stack[--sp];
            int x = x0 + i % w, y = y0 + i / w;
            if (x > x0) sp = seed(out, stack, sp, x - 1, y, x0, y0, w);
            if (x < x1) sp = seed(out, stack, sp, x + 1, y, x0, y0, w);
            if (y > y0) sp = seed(out, stack, sp, x, y - 1, x0, y0, w);
            if (y < y1) sp = seed(out, stack, sp, x, y + 1, x0, y0, w);
        }
        int filled = 0;
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                if (!out[(y - y0) * w + (x - x0)] && (cells[y * GRID + x] & 0xff) != 255) {
                    cells[y * GRID + x] = (byte) 255;
                    filled++;
                }
            }
        }
        return filled;
    }

    private int seed(boolean[] out, int[] stack, int sp, int x, int y, int x0, int y0, int w) {
        int i = (y - y0) * w + (x - x0);
        if (out[i] || (cells[y * GRID + x] & 0xff) > WALL) return sp;
        out[i] = true;
        stack[sp++] = i;
        return sp;
    }

    /** Sample of corner (x, y) as value / 255; the grid's outer ring is 0. */
    private float sample(int x, int y) {
        if (x <= 0 || y <= 0 || x >= GRID - 1 || y >= GRID - 1) return 0f;
        return (cells[y * GRID + x] & 0xff) / 255f;
    }

    /**
     * The outline: marching squares at {@link #ISO}, joined into rings, the
     * largest-area ring kept, wound positive, simplified to at most
     * maxPoints. Returns {xs, zs} in floor metres, or null when no ring of
     * three or more points exists.
     */
    public float[][] outline(int maxPoints) {
        if (!painted) return null;
        int x0 = Math.max(0, minX - 1), x1 = Math.min(GRID - 2, maxX + 1);
        int y0 = Math.max(0, minY - 1), y1 = Math.min(GRID - 2, maxY + 1);
        // Segment ends keyed by their position so rings join exactly.
        Map<Long, List<float[]>> byEnd = new HashMap<>();
        List<float[]> segs = new ArrayList<>();
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                float[] v = {sample(x, y), sample(x + 1, y), sample(x + 1, y + 1), sample(x, y + 1)};
                int c = 0;
                for (int i = 0; i < 4; i++) if (v[i] >= ISO) c |= 1 << i;
                if (c == 0 || c == 15) continue;
                // Crossing points on each side whose corners differ.
                float[][] pts = new float[4][];
                int[][] corner = {{x, y}, {x + 1, y}, {x + 1, y + 1}, {x, y + 1}};
                for (int s = 0; s < 4; s++) {
                    int a = s, b = (s + 1) & 3;
                    boolean ia = v[a] >= ISO, ib = v[b] >= ISO;
                    if (ia == ib) continue;
                    float t = Math.abs(v[b] - v[a]) < 1e-6f ? 0.5f : (ISO - v[a]) / (v[b] - v[a]);
                    t = Math.max(0f, Math.min(1f, t));
                    pts[s] = new float[] {corner[a][0] + (corner[b][0] - corner[a][0]) * t,
                                          corner[a][1] + (corner[b][1] - corner[a][1]) * t};
                }
                // Pair the crossings. Saddles (5, 10) are split so the inside
                // stays connected along the centre's own value.
                float centre = (v[0] + v[1] + v[2] + v[3]) / 4f;
                if (c == 5 || c == 10) {
                    boolean join = (centre >= ISO) == (c == 5);
                    if (join) { addSeg(segs, byEnd, pts[0], pts[1]); addSeg(segs, byEnd, pts[2], pts[3]); }
                    else { addSeg(segs, byEnd, pts[3], pts[0]); addSeg(segs, byEnd, pts[1], pts[2]); }
                } else {
                    float[] p = null;
                    for (int s = 0; s < 4; s++) {
                        if (pts[s] == null) continue;
                        if (p == null) p = pts[s]; else { addSeg(segs, byEnd, p, pts[s]); p = null; }
                    }
                }
            }
        }
        List<float[]> best = null;
        double bestArea = 0;
        boolean[] used = new boolean[segs.size()];
        Map<float[], Integer> index = new java.util.IdentityHashMap<>();
        for (int i = 0; i < segs.size(); i++) index.put(segs.get(i), i);
        for (int i = 0; i < segs.size(); i++) {
            if (used[i]) continue;
            used[i] = true;
            float[] s = segs.get(i);
            List<float[]> ring = new ArrayList<>();
            ring.add(new float[] {s[0], s[1]});
            float ex = s[2], ey = s[3];
            while (true) {
                float[] next = null;
                for (float[] cand : byEnd.getOrDefault(key(ex, ey), java.util.Collections.emptyList())) {
                    if (!used[index.get(cand)]) { next = cand; break; }
                }
                if (next == null) break;
                used[index.get(next)] = true;
                ring.add(new float[] {ex, ey});
                if (key(next[0], next[1]) == key(ex, ey)) { ex = next[2]; ey = next[3]; }
                else { ex = next[0]; ey = next[1]; }
            }
            if (ring.size() < 3) continue;
            double a = Math.abs(signedArea(ring));
            if (a > bestArea) { bestArea = a; best = ring; }
        }
        if (best == null) return null;
        int n = best.size();
        float[] xs = new float[n], zs = new float[n];
        for (int i = 0; i < n; i++) {
            xs[i] = originX + toMetres(best.get(i)[0]);
            zs[i] = originZ + toMetres(best.get(i)[1]);
        }
        if (shoelace(xs, zs) < 0) { reverse(xs); reverse(zs); }
        float tol = SIMPLIFY_M;
        float[][] out = simplify(xs, zs, tol);
        while (out[0].length > maxPoints && tol < 1f) {
            tol *= 1.5f;
            out = simplify(xs, zs, tol);
        }
        return out[0].length >= 3 ? out : null;
    }

    private static void addSeg(List<float[]> segs, Map<Long, List<float[]>> byEnd, float[] a, float[] b) {
        float[] s = {a[0], a[1], b[0], b[1]};
        segs.add(s);
        byEnd.computeIfAbsent(key(a[0], a[1]), k -> new ArrayList<>()).add(s);
        byEnd.computeIfAbsent(key(b[0], b[1]), k -> new ArrayList<>()).add(s);
    }

    /** Stock joins ends within 1e-4 grid units; positions are rounded to that. */
    private static long key(float x, float y) {
        return (Math.round(x * 1e4) << 32) ^ (Math.round(y * 1e4) & 0xffffffffL);
    }

    private static double signedArea(List<float[]> r) {
        double a = 0;
        for (int i = 0; i < r.size(); i++) {
            float[] p = r.get(i), q = r.get((i + 1) % r.size());
            a += (double) p[0] * q[1] - (double) q[0] * p[1];
        }
        return a / 2;
    }

    /** Shoelace sum over (x, z), twice the signed area. */
    static double shoelace(float[] xs, float[] zs) {
        double a = 0;
        for (int i = 0; i < xs.length; i++) {
            int j = (i + 1) % xs.length;
            a += (double) xs[i] * zs[j] - (double) xs[j] * zs[i];
        }
        return a;
    }

    private static void reverse(float[] a) {
        for (int i = 0, j = a.length - 1; i < j; i++, j--) { float t = a[i]; a[i] = a[j]; a[j] = t; }
    }

    /**
     * Douglas-Peucker on a closed ring: split at the vertex farthest from
     * vertex 0 (stock also starts from the farthest vertex), simplify both
     * halves, join.
     */
    static float[][] simplify(float[] xs, float[] zs, float tol) {
        int n = xs.length;
        if (n <= 3) return new float[][] {xs.clone(), zs.clone()};
        int far = 0;
        double fd = -1;
        for (int i = 1; i < n; i++) {
            double d = Math.hypot(xs[i] - xs[0], zs[i] - zs[0]);
            if (d > fd) { fd = d; far = i; }
        }
        boolean[] keep = new boolean[n];
        keep[0] = keep[far] = true;
        dp(xs, zs, 0, far, tol, keep);
        dp(xs, zs, far, n, tol, keep);
        int m = 0;
        for (boolean k : keep) if (k) m++;
        if (m < 3) {   // a ring needs three points; keep the farthest from the 0-far line
            int extra = -1; double ed = -1;
            for (int i = 1; i < n; i++) {
                if (keep[i]) continue;
                double d = segDist(xs[i], zs[i], xs[0], zs[0], xs[far], zs[far]);
                if (d > ed) { ed = d; extra = i; }
            }
            if (extra >= 0) { keep[extra] = true; m++; }
        }
        float[] ox = new float[m], oz = new float[m];
        for (int i = 0, k = 0; i < n; i++) if (keep[i]) { ox[k] = xs[i]; oz[k] = zs[i]; k++; }
        return new float[][] {ox, oz};
    }

    /** Simplifies vertices a..b (b may equal n, meaning vertex 0 again). */
    private static void dp(float[] xs, float[] zs, int a, int b, float tol, boolean[] keep) {
        int n = xs.length;
        if (b - a < 2) return;
        float ax = xs[a], az = zs[a], bx = xs[b % n], bz = zs[b % n];
        int idx = -1;
        double md = tol;
        for (int i = a + 1; i < b; i++) {
            double d = segDist(xs[i], zs[i], ax, az, bx, bz);
            if (d > md) { md = d; idx = i; }
        }
        if (idx < 0) return;
        keep[idx] = true;
        dp(xs, zs, a, idx, tol, keep);
        dp(xs, zs, idx, b, tol, keep);
    }

    private static double segDist(float px, float pz, float ax, float az, float bx, float bz) {
        double dx = bx - ax, dz = bz - az, len2 = dx * dx + dz * dz;
        double t = len2 == 0 ? 0 : Math.max(0, Math.min(1, ((px - ax) * dx + (pz - az) * dz) / len2));
        return Math.hypot(ax + t * dx - px, az + t * dz - pz);
    }
}
