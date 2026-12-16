package io.github.bubbagum88.questshell.core;

/**
 * How big a window is in space, from its size in panel pixels (spec 47).
 * Windows are measured in pixels, and the space they cover follows from one
 * number, pixels per degree: a window W pixels wide covers W / ppd degrees of
 * view at any distance. Pure arithmetic, no Android.
 */
public final class PanelGeometry {
    /** Spec 47 section 0: what the shell uses when ro.ovr.displaydensity is unset. */
    public static final int DEFAULT_PPD = 16;
    /** Spec 47 section 3: the window every resize is forced into. */
    public static final int MIN_W = 320, MAX_W = 1600, MIN_H = 500, MAX_H = 960;

    private PanelGeometry() {}

    /** Supersample factor from a property value: 1 to 3, anything else is 1. */
    public static int ssFromProperty(String value) {
        if (value == null) return 1;
        try {
            int v = Integer.parseInt(value.trim());
            return v < 1 ? 1 : Math.min(v, 3);
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    /** The value of ro.ovr.displaydensity, or the default when it is missing or not a positive integer. */
    public static int ppdFromProperty(String value) {
        if (value == null) return DEFAULT_PPD;
        try {
            int v = Integer.parseInt(value.trim());
            return v > 0 ? v : DEFAULT_PPD;
        } catch (NumberFormatException e) {
            return DEFAULT_PPD;
        }
    }

    /** Degrees of view that widthPx panel pixels cover. */
    public static float degrees(int widthPx, int ppd) {
        return (float) widthPx / ppd;
    }

    /**
     * Width in metres of a flat quad at distance metres that covers the same
     * angle as widthPx pixels would (spec 47 measures width as yaw angle).
     */
    public static float flatWidthM(int widthPx, int ppd, float distanceM) {
        double half = Math.toRadians(degrees(widthPx, ppd) / 2.0);
        return (float) (2.0 * distanceM * Math.tan(half));
    }

    /** Height of a flat quad, keeping square pixels. */
    public static float flatHeightM(int widthPx, int heightPx, float widthM) {
        return widthM * heightPx / widthPx;
    }

    /**
     * A window's own resize limits (manifest meta-data, order: min width, max
     * width, min height, max height; anything but four numbers is ignored)
     * forced into the shell's fixed window. A max of 0 means the cap.
     * Returns {minW, maxW, minH, maxH}.
     */
    public static int[] resizeLimits(String manifestValue) {
        int[] v = {0, 0, 0, 0};
        if (manifestValue != null) {
            String[] parts = manifestValue.split(",", -1);
            if (parts.length == 4) {
                try {
                    int[] p = new int[4];
                    for (int i = 0; i < 4; i++) p[i] = Integer.parseInt(parts[i].trim());
                    v = p;
                } catch (NumberFormatException ignored) {
                    // parse errors are ignored, as the shell does
                }
            }
        }
        int minW = Math.max(v[0], MIN_W);
        int maxW = v[1] == 0 ? MAX_W : Math.min(v[1], MAX_W);
        int minH = Math.max(v[2], MIN_H);
        int maxH = v[3] == 0 ? MAX_H : Math.min(v[3], MAX_H);
        return new int[] {minW, maxW, minH, maxH};
    }

    /** px = round(layoutScale * dp) */
    public static int dpToPx(float layoutScale, float dp) {
        return Math.round(layoutScale * dp);
    }

    public static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /**
     * Side-by-side packing (spec 47 section 2, VrShell's side-by-side layout).
     * Windows on one side of an anchor sit edge to edge, outward from it: each
     * centre is the previous outer edge plus the gap plus half its own width.
     * VrShell runs this every time a window's size changes, so a window that
     * grows or closes pushes or pulls the ones further out, and none overlap.
     *
     * @param edgeDeg   the anchor's outer edge, degrees from the centre line
     * @param widthsDeg the windows' widths in degrees, nearest the anchor first
     * @param gapDeg    the gap between neighbours, degrees
     * @return each window's centre, degrees from the centre line (same order)
     */
    public static float[] packOutward(float edgeDeg, float[] widthsDeg, float gapDeg) {
        float[] centres = new float[widthsDeg.length];
        float edge = edgeDeg;
        for (int i = 0; i < widthsDeg.length; i++) {
            centres[i] = edge + gapDeg + widthsDeg[i] / 2f;
            edge = centres[i] + widthsDeg[i] / 2f;
        }
        return centres;
    }

    /** VrShell's resize zone: within this many dp of a window's side (spec 47 section 3). */
    public static final int RESIZE_EDGE_DP = 24;

    /**
     * Which resize corner a point on a window is in (spec 47 section 3: the
     * system resizes a window from its four corners; the pointer counts as on
     * a resize edge within {@link #RESIZE_EDGE_DP} of the side). A corner is
     * where a vertical and a horizontal edge zone meet.
     *
     * @param x     pointer x in window pixels, 0 at the left
     * @param y     pointer y in window pixels, 0 at the top
     * @param zone  the edge zone in the same pixels (24 dp times layout scale
     *              and any supersampling)
     * @return -1 for a left corner, 1 for a right corner, 0 for none
     */
    public static int resizeCorner(float x, float y, float width, float height, float zone) {
        if (x < 0 || y < 0 || x > width || y > height) return 0;
        boolean top = y <= zone, bottom = y >= height - zone;
        if (!top && !bottom) return 0;
        if (x <= zone) return -1;
        if (x >= width - zone) return 1;
        return 0;
    }
}
