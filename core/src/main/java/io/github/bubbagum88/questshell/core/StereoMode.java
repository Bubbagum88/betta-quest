package io.github.bubbagum88.questshell.core;

/**
 * Stereo layout of a panel layer, as the last number of VrShell's
 * {@code layerResize <layer> <w> <h> <shape> <stereo>} word.
 *
 * RECONSTRUCTED (2026-12-14): commit 104c2ef ("Stereoscopic 3D support")
 * uses this class but never committed it. Rebuilt from how that commit
 * uses it; the numbers are VrShell's panel-layer stereo values (0 mono,
 * 1 left/right, 2 top/bottom). Replace with Anonymous941's original when
 * it is pushed.
 */
public enum StereoMode {
    MONO(0),
    LEFT_RIGHT(1),
    TOP_BOTTOM(2);

    /** The number VrShell reads in {@code layerResize}. */
    public final int value;

    StereoMode(int value) {
        this.value = value;
    }
}
