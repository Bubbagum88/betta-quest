package io.github.bubbagum88.questshell.core;

import java.util.Locale;

/**
 * The floor and play-area boundary on LineageOS, as Monado on the Quest 1
 * keeps them (monado-quest1 PR 7, {@code quest1_track_shm.h}). Meta's
 * trackingservice has no floor or boundary of its own on Lineage, so Betta
 * sets them the way Guardian does on Meta's OS: touch the floor, then draw
 * the outline (spec 45, guardian-boundary spec).
 *
 * <p>Commands go one per line into {@link #COMMAND_FILE}; Monado applies them
 * within about 250 ms and rewrites {@link #STATUS_FILE}. Coordinates are in
 * the STAGE space as Betta sees it. Both reset when trackingservice restarts
 * (no persisted room map yet).
 *
 * <p>Betta's root helper writes and reads the files; this class builds and
 * checks every line, so the helper never passes free text through.
 */
public final class Playspace {
    public static final String COMMAND_FILE = "/dev/q1track/playspace-cmd";
    public static final String STATUS_FILE = "/dev/q1track/playspace";
    /** Monado keeps at most this many boundary points. */
    public static final int MAX_POINTS = 64;
    /** Anything further than this from the origin (metres) is a bad reading, not a room. */
    static final float MAX_METRES = 20f;

    private Playspace() {}

    /** "floor Y": the floor is at height y in STAGE now. Null when y isn't a sane height. */
    public static String floor(float y) {
        if (!sane(y)) return null;
        return "floor " + num(y);
    }

    public static String floorReset() { return "floor_reset"; }

    public static String boundaryClear() { return "boundary_clear"; }

    /**
     * "boundary X Z X Z ...", from a play area's outline. Thinned evenly to
     * {@link #MAX_POINTS} when longer. Null for fewer than 3 points or any
     * point out of range.
     */
    public static String boundary(PlayArea area) {
        int n = area.size();
        if (n < 3) return null;
        int keep = Math.min(n, MAX_POINTS);
        StringBuilder b = new StringBuilder("boundary");
        for (int k = 0; k < keep; k++) {
            int i = (int) ((long) k * n / keep);
            float x = area.x(i), z = area.z(i);
            if (!sane(x) || !sane(z)) return null;
            b.append(' ').append(num(x)).append(' ').append(num(z));
        }
        return b.toString();
    }

    /**
     * True for a line this class could have built (the helper checks every
     * line it is asked to write with this).
     */
    public static boolean valid(String line) {
        if (line == null) return false;
        if (line.equals("floor_reset") || line.equals("boundary_clear")) return true;
        String[] a = line.split(" ");
        if (a[0].equals("floor")) return a.length == 2 && saneText(a[1]);
        if (!a[0].equals("boundary")) return false;
        int values = a.length - 1;
        if (values < 6 || values % 2 != 0 || values / 2 > MAX_POINTS) return false;
        for (int i = 1; i < a.length; i++) if (!saneText(a[i])) return false;
        return true;
    }

    /** What Monado last reported ({@link #STATUS_FILE}). */
    public static final class Status {
        public boolean floorSet;
        public float liftM;
        public float boundsW, boundsD;
        public float[] boundaryX = new float[0], boundaryZ = new float[0];

        public boolean hasBoundary() { return boundaryX.length >= 3; }
    }

    /** Parses the status file's text; null when it isn't version 1. Unknown lines are skipped. */
    public static Status parse(String text) {
        if (text == null) return null;
        Status s = new Status();
        boolean version = false;
        for (String raw : text.split("\n")) {
            String[] a = raw.trim().split("\\s+");
            if (a.length == 0 || a[0].isEmpty()) continue;
            try {
                switch (a[0]) {
                    case "version": version = a.length == 2 && a[1].equals("1"); break;
                    case "floor_set": s.floorSet = a.length == 2 && a[1].equals("1"); break;
                    case "lift_m": if (a.length == 2) s.liftM = Float.parseFloat(a[1]); break;
                    case "bounds_m":
                        if (a.length == 3) { s.boundsW = Float.parseFloat(a[1]); s.boundsD = Float.parseFloat(a[2]); }
                        break;
                    case "boundary": {
                        int n = (a.length - 1) / 2;
                        if ((a.length - 1) % 2 != 0) break;
                        s.boundaryX = new float[n];
                        s.boundaryZ = new float[n];
                        for (int i = 0; i < n; i++) {
                            s.boundaryX[i] = Float.parseFloat(a[1 + 2 * i]);
                            s.boundaryZ[i] = Float.parseFloat(a[2 + 2 * i]);
                        }
                        break;
                    }
                    default: break;
                }
            } catch (NumberFormatException e) {
                // a half-written line: keep what parsed
            }
        }
        return version ? s : null;
    }

    private static boolean sane(float v) {
        return !Float.isNaN(v) && !Float.isInfinite(v) && Math.abs(v) <= MAX_METRES;
    }

    private static boolean saneText(String s) {
        if (!s.matches("-?\\d{1,2}\\.\\d{1,4}")) return false;
        return sane(Float.parseFloat(s));
    }

    private static String num(float v) {
        return String.format(Locale.US, "%.3f", v);
    }
}
