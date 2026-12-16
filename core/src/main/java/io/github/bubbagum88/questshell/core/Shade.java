package io.github.bubbagum88.questshell.core;

/** Colour helpers for baked depth: a tile is lit from above, so its top is a touch lighter and its bottom a touch darker. */
public final class Shade {
    private Shade() { }

    /** Moves each channel toward white (amount > 0) or black (amount < 0) by |amount| (0..1); alpha is kept. */
    public static int shift(int argb, float amount) {
        float a = Math.max(-1f, Math.min(1f, amount));
        int out = argb & 0xFF000000;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int c = (argb >> shift) & 0xFF;
            int target = a >= 0 ? 255 : 0;
            c = Math.round(c + (target - c) * Math.abs(a));
            out |= (c & 0xFF) << shift;
        }
        return out;
    }
}
