package com.oculus.panelapp.profile;

import io.github.bubbagum88.questshell.PanelFeatures;
import io.github.bubbagum88.questshell.PanelService;
import io.github.bubbagum88.questshell.core.ShellFeature;

import java.util.List;

/** Betta's stand-in for the SystemUX profile panel (spec 16), account-free. */
public class ProfilePanelService extends PanelService {
    @Override
    protected List<ShellFeature> features() {
        return PanelFeatures.profile();
    }
}
