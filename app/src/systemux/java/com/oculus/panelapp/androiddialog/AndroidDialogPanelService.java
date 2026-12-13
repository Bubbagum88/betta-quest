package com.oculus.panelapp.androiddialog;

import io.github.bubbagum88.questshell.PanelFeatures;
import io.github.bubbagum88.questshell.PanelService;
import io.github.bubbagum88.questshell.core.ShellFeature;
import io.github.bubbagum88.questshell.dialogs.DialogFeature;

import java.util.List;

/** Betta's stand-in for the SystemUX panel VrShell knows by this name (generated stub). */
public class AndroidDialogPanelService extends PanelService {
    @Override protected int getDefaultWidth() { return 600; }
    @Override protected int getDefaultHeight() { return 440; }

    @Override
    protected List<ShellFeature> features() {
        return PanelFeatures.dialog();
    }
}
