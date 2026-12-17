package io.github.bubbagum88.questshell.settings;

/**
 * How a settings slider reports values, as the v50 panel's slider does (read
 * from the decompiled panel): the value is clamped to min..max; while
 * dragging, a value within {@code snapRange} of {@code snapAnchor} becomes
 * the anchor, and a drag report is sent only when the value changes; on
 * release, a report is sent only when the value differs from the one at the
 * start of the touch. Pure, so it is tested without a device.
 */
final class SliderRule {
    final int min;
    final int max;
    private final Integer snapAnchor;
    private final int snapRange;
    private int value;
    private Integer atTouchStart;

    SliderRule(int min, int max, int value, Integer snapAnchor, int snapRange) {
        if (max < min) throw new IllegalArgumentException("max < min");
        this.min = min;
        this.max = max;
        this.snapAnchor = snapAnchor;
        this.snapRange = Math.max(0, snapRange);
        this.value = clamp(value);
    }

    int value() { return value; }

    /** The bar position (0..max-min) for the current value. */
    int progress() { return value - min; }

    int clamp(int v) { return Math.max(min, Math.min(max, v)); }

    void startTouch() { atTouchStart = value; }

    /**
     * The value a drag to bar position {@code progress} gives, or null when
     * nothing should be reported (same value as now).
     */
    Integer drag(int progress) {
        int v = clamp(progress + min);
        if (snapAnchor != null && v >= snapAnchor - snapRange && v <= snapAnchor + snapRange) v = clamp(snapAnchor);
        if (v == value) return null;
        value = v;
        return v;
    }

    /** The value to commit on release, or null when it equals the value at touch start. */
    Integer release() {
        Integer start = atTouchStart;
        atTouchStart = null;
        if (start == null || start == value) return null;
        return value;
    }
}
