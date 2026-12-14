package com.oculus.panelapp.assistant;

import io.github.bubbagum88.questshell.PanelFeatures;
import io.github.bubbagum88.questshell.PanelService;
import io.github.bubbagum88.questshell.core.ShellFeature;

import java.util.List;

/** Betta's stand-in for the SystemUX panel VrShell knows by this name (generated stub). */
public class AssistantPanelService extends PanelService {
    @Override
    protected List<ShellFeature> features() {
        // this automatically shows alongside the keyboard, so do nothing
        return PanelFeatures.none();
    }
}
