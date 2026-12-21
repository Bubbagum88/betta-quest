package io.github.bubbagum88.questshell.core;

/**
 * How far a thumbstick scrolls the panel under the pointer. Pure, so it is tested.
 *
 * <p>Betta's own numbers, not stock's (the decomp reading has none): a dead zone so a resting stick
 * never scrolls, then speed grows with the tilt up to a top speed in wheel lines per second.
 */
public final class StickScroll {
    private StickScroll() {}

    /** Below this tilt (of 1) nothing scrolls. */
    public static final float DEAD_ZONE = 0.2f;
    /** Wheel lines per second at full tilt; a line is about 64 px at 160 dpi (the view's scroll factor). */
    public static final float MAX_LINES_PER_SECOND = 8f;
    /** A frame longer than this is treated as this long, so a stall never throws the view far. */
    public static final float MAX_DT_SECONDS = 0.1f;

    /**
     * Wheel lines for one frame; positive scrolls up (stick pushed up), negative down.
     *
     * @param y the stick's vertical tilt, -1 (down) to 1 (up)
     * @param dtSeconds time since the last frame
     */
    public static float lines(float y, float dtSeconds) {
        float a = Math.abs(y);
        if (a <= DEAD_ZONE || dtSeconds <= 0f) return 0f;
        if (a > 1f) a = 1f;
        float t = (a - DEAD_ZONE) / (1f - DEAD_ZONE);   // 0 at the edge of the dead zone, 1 at full tilt
        float dt = Math.min(dtSeconds, MAX_DT_SECONDS);
        return Math.signum(y) * t * MAX_LINES_PER_SECOND * dt;
    }
}
