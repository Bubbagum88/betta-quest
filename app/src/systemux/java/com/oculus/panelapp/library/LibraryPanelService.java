package com.oculus.panelapp.library;

import io.github.bubbagum88.questshell.PanelFeatures;
import io.github.bubbagum88.questshell.PanelService;
import io.github.bubbagum88.questshell.core.ShellFeature;

import java.util.List;

/** Betta's Library panel (spec 15), under the name VrShell knows. */
public class LibraryPanelService extends PanelService {
    @Override
    protected List<ShellFeature> features() {
        return PanelFeatures.library();
    }
}
