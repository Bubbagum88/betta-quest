package com.oculus.panelapp.anytimeui;

import io.github.bubbagum88.questshell.PanelFeatures;
import io.github.bubbagum88.questshell.PanelService;
import io.github.bubbagum88.questshell.core.ShellFeature;

import java.util.List;

/** Betta's stand-in for the SystemUX panel VrShell knows by this name (generated stub). */
public class AnytimeUIAndroidPanelService extends PanelService {
    @Override protected int getDefaultWidth() { return 1079; }
    @Override protected int getDefaultHeight() { return 68; }

    @Override
    protected List<ShellFeature> features() {
        return PanelFeatures.dock();
    }
}
