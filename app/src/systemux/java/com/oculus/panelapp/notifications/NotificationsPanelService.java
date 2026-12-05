package com.oculus.panelapp.notifications;

import io.github.bubbagum88.questshell.PanelFeatures;
import io.github.bubbagum88.questshell.PanelService;
import io.github.bubbagum88.questshell.core.ShellFeature;

import java.util.List;

/** Betta's notifications panel (spec 13), under the name VrShell knows. */
public class NotificationsPanelService extends PanelService {
    @Override
    protected List<ShellFeature> features() {
        return PanelFeatures.notifications();
    }
}
