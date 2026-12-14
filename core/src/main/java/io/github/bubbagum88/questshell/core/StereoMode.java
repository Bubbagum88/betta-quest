package io.github.bubbagum88.questshell.core;

/** VrShell stereo modes. */
public enum StereoMode {
    MONO(0),
    SIDE_BY_SIDE(1),
    TOP_BOTTOM(2);

    public final int value;

    StereoMode(int value) {
        this.value = value;
    }
}
