package io.github.bubbagum88.betta.panelhost;

import io.github.bubbagum88.betta.panelhost.IPanelHostCallback;

/** The framework to Betta (docs/PANEL-API.md). Only the system (uid 1000) may call. */
interface IPanelHost {
    /**
     * An app is about to open on the main display. Returns the id of a display
     * Betta made for it (the framework launches the app there), or -1: open it
     * on display 0. taskId is -1 when the task does not exist yet.
     */
    int requestPanel(String pkg, String component, int taskId, int userId);

    /** The task shown on a display ended: Betta closes the window. */
    void onTaskRemoved(int displayId);

    void registerCallback(IPanelHostCallback callback);

    void unregisterCallback(IPanelHostCallback callback);
}
