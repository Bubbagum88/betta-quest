package io.github.bubbagum88.questshell.core;

/**
 * The kinds of thing the over-game overlay shows (spec 42, section 2). The
 * assistant flow is dropped (spec 42, "our deliberate changes").
 */
public enum OverlayFlow {
    /** An OS dialog that does not take input from the game. */
    OS_DIALOG(false),
    /** An OS dialog that takes focus (spec 42: the exclusive one). */
    EXCLUSIVE_DIALOG(true),
    KEYBOARD(true),
    GUARDIAN(false),
    DESKTOP(true),
    /** Things that must not take focus (spec 42). */
    NON_MODAL(false);

    private final boolean takesInputFocus;

    OverlayFlow(boolean takesInputFocus) { this.takesInputFocus = takesInputFocus; }

    /**
     * Whether the flow takes pointer focus from the running app. Spec 42 states
     * this only for EXCLUSIVE_DIALOG (takes) and NON_MODAL (does not); the other
     * values are inferred and need the headset check.
     */
    public boolean takesInputFocus() { return takesInputFocus; }
}
