package com.oculus.panelapp.notificationinspector;

import io.github.bubbagum88.questshell.PanelFeatures;
import io.github.bubbagum88.questshell.PanelService;
import io.github.bubbagum88.questshell.core.ShellFeature;

import java.util.List;

/** Kept as a note: stock's inspector only reads Meta's servers (account-only), which Betta drops. */
public class NotificationInspectorPanelService extends PanelService {
    @Override
    protected List<ShellFeature> features() {
        return PanelFeatures.note("Notification inspector",
                "Meta's version shows a notification's record from Meta's servers, "
                        + "so it needs a Meta account. Betta has no account and nothing to show here.");
    }
}
