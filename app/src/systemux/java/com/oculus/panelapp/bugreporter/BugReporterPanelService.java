package com.oculus.panelapp.bugreporter;

import io.github.bubbagum88.questshell.PanelFeatures;
import io.github.bubbagum88.questshell.PanelService;
import io.github.bubbagum88.questshell.core.ShellFeature;

import java.util.List;

/** Betta's stand-in for the SystemUX panel VrShell knows by this name (generated stub). */
public class BugReporterPanelService extends PanelService {
    @Override
    protected List<ShellFeature> features() {
        return PanelFeatures.note("Bug report",
                "A local bug report: logs saved on the headset, nothing sent to Meta.");
    }
}
