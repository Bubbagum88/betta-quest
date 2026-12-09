package io.github.bubbagum88.questshell.core;

import java.util.EnumSet;

public enum PanelButton {
    A(1L),
    B(1L << 1),
    X(1L << 2),
    Y(1L << 3),
    BACK(1L << 5),
    RIGHT_TRIGGER(1L << 8),
    TOUCH(1L << 22), // ?
    REMOTE_TOUCH(1L << 31), // ?
    JOYSTICK_PRESS(1L << 33),
    REMOTE_TRIGGER(1L << 34), // ?
    HOME(1L << 35),
    JOYSTICK_MOVE(1L << 36),
    GRIP(1L << 37); // left or right

    public final long value;

    PanelButton(long value) {
        this.value = value;
    }

    public static long buttonsToValue(EnumSet<PanelButton> buttons) {
        long value = 0L;
        for (PanelButton button : buttons) {
            value |= button.value;
        }
        return value;
    }
}
