package com.oculus.panelapp.controllersettings;

import io.github.bubbagum88.questshell.PanelFeatures;
import io.github.bubbagum88.questshell.PanelService;
import io.github.bubbagum88.questshell.core.ShellFeature;

import java.util.List;

/** Betta's controller settings panel (spec 21), under the name VrShell knows. */
public class ControllerSettingsPanelService extends PanelService {
    @Override
    protected List<ShellFeature> features() {
        return PanelFeatures.controllerSettings();
    }
}
