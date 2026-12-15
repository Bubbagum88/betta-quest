package com.oculus.panelapp.appmenu;

import io.github.bubbagum88.questshell.PanelFeatures;
import io.github.bubbagum88.questshell.PanelService;
import io.github.bubbagum88.questshell.core.ShellFeature;

import java.util.List;

/** Betta's stand-in for the SystemUX panel VrShell knows by this name (generated stub). */
public class AppMenuPanelService extends PanelService {
    @Override protected int getDefaultWidth() { return 340; }
    @Override protected int getDefaultHeight() { return 460; }

    @Override
    protected List<ShellFeature> features() {
        return PanelFeatures.appMenu();
    }
}
