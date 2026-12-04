package com.oculus.panelapp.controllersettings;

import io.github.bubbagum88.questshell.PanelFeatures;
import io.github.bubbagum88.questshell.PanelService;
import io.github.bubbagum88.questshell.core.ShellFeature;

import java.util.List;

/** Betta's stand-in for the SystemUX panel VrShell knows by this name (generated stub). */
public class ControllerSettingsPanelService extends PanelService {
    @Override
    protected List<ShellFeature> features() {
        return PanelFeatures.note("Controllers",
                "Remap, swap hands, haptics, pairing.");
    }
}
