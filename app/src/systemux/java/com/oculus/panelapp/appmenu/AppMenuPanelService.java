package com.oculus.panelapp.appmenu;

import io.github.bubbagum88.questshell.PanelFeatures;
import io.github.bubbagum88.questshell.PanelService;
import io.github.bubbagum88.questshell.core.ShellFeature;

import java.util.List;

/** Betta's stand-in for the SystemUX panel VrShell knows by this name (generated stub). */
public class AppMenuPanelService extends PanelService {
    @Override
    protected List<ShellFeature> features() {
        return PanelFeatures.note("App menu",
                "An app's menu: details, uninstall, window size.");
    }
}
