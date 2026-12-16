package io.github.bubbagum88.questshell.core;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Betta's play area (a rhyme of Meta's Guardian boundary, quest1-DECOMP
 * research/meta-os/specs/guardian-boundary.md): the user traces the floor
 * with a controller, and the trace becomes one closed, smooth outline.
 *
 * <p>The stock steps (read from the decomp: names only) are mark grid tiles,
 * flood-fill the inside, collect edge segments, smooth, emit points. Betta
 * does the same steps its own way:
 * <ol>
 *   <li>Mark: every tile of a {@link #TILE_M} grid the traced path crosses.
 *   <li>Flood: fill the outside from beyond the trace's bounds; every tile
 *       that is neither outside nor marked is inside, and the marked tiles
 *       count as inside too (the user stands on what they traced).
 *   <li>Edges: the sides of inside tiles that face an outside tile, chained
 *       into one loop (the longest, if a stray trace made islands).
 *   <li>Smooth: Chaikin corner cutting, {@link #SMOOTH_PASSES} times
 *       (Betta's choice; the stock smoothing method was not traced).
 * </ol>
 * The outline is on the floor plane, x and z in metres. Pure logic, no
 * Android ({@code PlayAreaTest}).
 */
public final class PlayArea {
    /** Grid tile size, metres. Betta's choice. */
    public static final float TILE_M = 0.1f;
    /** Chaikin passes over the stair-step outline. */
    public static final int SMOOTH_PASSES = 3;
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
        // 1. Mark the tiles the path crosses, closing the path back to its start.
        Map<Long, Boolean> marked = new HashMap<>();
        int minI = Integer.MAX_VALUE, minJ = Integer.MAX_VALUE, maxI = Integer.MIN_VALUE, maxJ = Integer.MIN_VALUE;
        int n = traceX.length;
        for (int k = 0; k < n; k++) {
            float ax = traceX[k], az = traceZ[k], bx = traceX[(k + 1) % n], bz = traceZ[(k + 1) % n];
            float len = (float) Math.hypot(bx - ax, bz - az);
            int steps = Math.max(1, (int) Math.ceil(len / (TILE_M * 0.25f)));
            for (int s = 0; s <= steps; s++) {
                float t = (float) s / steps;
                int i = tile(ax + (bx - ax) * t), j = tile(az + (bz - az) * t);
                marked.put(key(i, j), Boolean.TRUE);
                minI = Math.min(minI, i); maxI = Math.max(maxI, i);
                minJ = Math.min(minJ, j); maxJ = Math.max(maxJ, j);
            }
        }
        // 2. Flood the outside from a ring one tile beyond the bounds.
        int i0 = minI - 1, i1 = maxI + 1, j0 = minJ - 1, j1 = maxJ + 1;
        int w = i1 - i0 + 1, h = j1 - j0 + 1;
        boolean[] outside = new boolean[w * h];
        ArrayDeque<int[]> queue = new ArrayDeque<>();
        queue.add(new int[] {i0, j0});
        outside[0] = true;
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!queue.isEmpty()) {
            int[] c = queue.poll();
            for (int[] d : dirs) {
                int i = c[0] + d[0], j = c[1] + d[1];
                if (i < i0 || i > i1 || j < j0 || j > j1) continue;
                int idx = (j - j0) * w + (i - i0);
                if (outside[idx] || marked.containsKey(key(i, j))) continue;
                outside[idx] = true;
                queue.add(new int[] {i, j});
            }
        }
        int insideTiles = 0;
        for (boolean o : outside) if (!o) insideTiles++;
        if (insideTiles * TILE_M * TILE_M < MIN_AREA_M2) return null;
        // 3. Edges: each inside tile's side that faces outside, as a directed
        //    corner-to-corner segment, all going the same way round the inside.
        Map<Long, List<long[]>> from = new HashMap<>();
        for (int j = j0; j <= j1; j++) {
            for (int i = i0; i <= i1; i++) {
                if (outside[(j - j0) * w + (i - i0)]) continue;
                if (isOut(outside, i, j - 1, i0, j0, w, h)) addEdge(from, i + 1, j, i, j);
                if (isOut(outside, i + 1, j, i0, j0, w, h)) addEdge(from, i + 1, j + 1, i + 1, j);
                if (isOut(outside, i, j + 1, i0, j0, w, h)) addEdge(from, i, j + 1, i + 1, j + 1);
                if (isOut(outside, i - 1, j, i0, j0, w, h)) addEdge(from, i, j, i, j + 1);
            }
        }
        List<int[]> loop = longestLoop(from);
        if (loop.size() < 3) return null;
        // 4. Smooth.
        float[] px = new float[loop.size()], pz = new float[loop.size()];
        for (int k = 0; k < loop.size(); k++) {
            px[k] = loop.get(k)[0] * TILE_M;
            pz[k] = loop.get(k)[1] * TILE_M;
        }
        for (int p = 0; p < SMOOTH_PASSES; p++) {
            int m = px.length;
            float[] qx = new float[m * 2], qz = new float[m * 2];
            for (int k = 0; k < m; k++) {
                float ax = px[k], az = pz[k], bx = px[(k + 1) % m], bz = pz[(k + 1) % m];
                qx[2 * k] = 0.75f * ax + 0.25f * bx;     qz[2 * k] = 0.75f * az + 0.25f * bz;
                qx[2 * k + 1] = 0.25f * ax + 0.75f * bx; qz[2 * k + 1] = 0.25f * az + 0.75f * bz;
            }
            px = qx;
            pz = qz;
        }
        return new PlayArea(px, pz);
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

    private static int tile(float v) { return (int) Math.floor(v / TILE_M); }

    private static long key(int i, int j) { return ((long) i << 32) ^ (j & 0xffffffffL); }

    private static boolean isOut(boolean[] outside, int i, int j, int i0, int j0, int w, int h) {
        int a = i - i0, b = j - j0;
        return a < 0 || b < 0 || a >= w || b >= h || outside[b * w + a];
    }

    private static void addEdge(Map<Long, List<long[]>> from, int ai, int aj, int bi, int bj) {
        from.computeIfAbsent(key(ai, aj), k -> new ArrayList<>()).add(new long[] {ai, aj, bi, bj});
    }

    /** Chains the directed edges into loops and returns the longest one's corners. */
    private static List<int[]> longestLoop(Map<Long, List<long[]>> from) {
        List<int[]> best = Collections.emptyList();
        while (!from.isEmpty()) {
            Long startKey = from.keySet().iterator().next();
            List<int[]> loop = new ArrayList<>();
            Long at = startKey;
            while (true) {
                List<long[]> out = from.get(at);
                if (out == null || out.isEmpty()) break;
                long[] e = out.remove(out.size() - 1);
                if (out.isEmpty()) from.remove(at);
                loop.add(new int[] {(int) e[0], (int) e[1]});
                at = key((int) e[2], (int) e[3]);
                if (at.equals(startKey) && !from.containsKey(at)) break;
            }
            if (loop.size() > best.size()) best = loop;
        }
        return best;
    }
}
