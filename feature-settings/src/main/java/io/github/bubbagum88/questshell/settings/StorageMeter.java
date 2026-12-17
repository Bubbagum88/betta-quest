package io.github.bubbagum88.questshell.settings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The storage section's meter: which parts the headset's space splits into, in what order,
 * and how wide each part is drawn. Pure, so it is tested without a headset.
 *
 * <p>Rules from the stock Settings storage page (quest1-DECOMP
 * research/shell/port-map/settings-classes.md, storage rows; values read from v50):
 * <ul>
 *   <li>The headset's size is the data partition's size rounded up to 32, 64, 128 or 256 GiB;
 *       "System" is that size minus the partition (plus tracked keyboards, which Betta has none of).</li>
 *   <li>Parts with a size over 0 are sorted biggest first, ties by name; then "Other users"
 *       (headset size minus free minus everything counted) if more than one user, then "Free".</li>
 *   <li>Each part is drawn max(round(size / total * width), 2) wide; parts sit 1 apart and
 *       the bar's two ends are rounded.</li>
 * </ul>
 */
final class StorageMeter {
    static final long GIB = 1L << 30;
    private static final long[] SIZES = {32 * GIB, 64 * GIB, 128 * GIB, 256 * GIB};

    /** Stock bar height, end radius and gap, in dp. */
    static final int BAR_HEIGHT = 16, END_RADIUS = 4, GAP = 1, MIN_WIDTH = 2;
    /** Legend dot size and the space after each legend name, in dp. */
    static final int DOT = 8, LEGEND_GAP = 16;

    /** One kind of content; colours are stock's values for each kind. */
    enum Kind {
        APPS("Apps", 0xFFFF7C7C),
        ENVIRONMENTS("Environments", 0xFF00A2C0),
        PICTURES("Pictures", 0xFFE99C03),
        SYSTEM("System", 0xFFA5A5A5),
        DOWNLOADS("Downloads", 0xFFBC83E9),
        SIDELOADED("Sideloaded APKs", 0xFFAF2581),
        OTHER_USERS("Other users", 0xFF2AA344),
        VIDEOS("Videos", 0xFFE36816),
        /** Drawn in the theme's empty-track colour, never in the legend. */
        FREE("Free", 0);

        final String label;
        final int color;

        Kind(String label, int color) { this.label = label; this.color = color; }
    }

    static final class Part {
        final Kind kind;
        final long bytes;

        Part(Kind kind, long bytes) { this.kind = kind; this.bytes = bytes; }

        @Override public String toString() { return kind + "=" + bytes; }
    }

    private StorageMeter() {}

    /** The headset's nominal size for a data partition of {@code partition} bytes. */
    static long headsetSize(long partition) {
        for (long size : SIZES) if (partition <= size) return size;
        return partition;
    }

    /** Space the partition table keeps from the data partition: the "System" part. */
    static long systemBytes(long partition) {
        return headsetSize(partition) - partition;
    }

    /**
     * The meter's parts in drawing order.
     *
     * @param counted   bytes per kind Betta counted (apps, media...), FREE/OTHER_USERS ignored
     * @param partition data partition size
     * @param free      free bytes on it
     * @param manyUsers more than one user on the headset
     */
    static List<Part> parts(java.util.Map<Kind, Long> counted, long partition, long free, boolean manyUsers) {
        List<Part> parts = new ArrayList<>();
        for (java.util.Map.Entry<Kind, Long> e : counted.entrySet()) {
            Kind kind = e.getKey();
            long bytes = e.getValue() == null ? 0 : e.getValue();
            if (kind == Kind.FREE || kind == Kind.OTHER_USERS || kind == Kind.SYSTEM || bytes <= 0) continue;
            parts.add(new Part(kind, bytes));
        }
        long system = systemBytes(partition);
        if (system > 0) parts.add(new Part(Kind.SYSTEM, system));
        Collections.sort(parts, (a, b) -> a.bytes != b.bytes
                ? Long.compare(b.bytes, a.bytes)
                : a.kind.label.compareTo(b.kind.label));
        long sum = 0;
        for (Part p : parts) sum += p.bytes;
        if (manyUsers) {
            long others = headsetSize(partition) - free - sum;
            if (others != 0) parts.add(new Part(Kind.OTHER_USERS, others));
        }
        if (free > 0) parts.add(new Part(Kind.FREE, free));
        return parts;
    }

    /** Width of each part for a bar {@code width} wide (same unit back). */
    static int[] widths(List<Part> parts, int width) {
        long total = 0;
        for (Part p : parts) total += p.bytes;
        int[] out = new int[parts.size()];
        for (int i = 0; i < out.length; i++) {
            long w = total <= 0 ? 0 : Math.round((double) parts.get(i).bytes / total * width);
            out[i] = (int) Math.max(w, MIN_WIDTH);
        }
        return out;
    }
}
