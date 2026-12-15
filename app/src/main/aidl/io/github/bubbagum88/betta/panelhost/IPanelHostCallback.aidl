package io.github.bubbagum88.betta.panelhost;

/** Betta to the framework. */
interface IPanelHostCallback {
    /** Betta closed a window (its close button, or Home leaving): end the task shown there. */
    void onPanelClosed(int displayId);
}
