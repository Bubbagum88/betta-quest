package com.oculus.panelapp.fileviewer;

import io.github.bubbagum88.questshell.PanelFeatures;
import io.github.bubbagum88.questshell.PanelService;
import io.github.bubbagum88.questshell.core.ShellFeature;

import java.util.List;

/** Betta's stand-in for the SystemUX file-viewer panel (spec 22): local captures, no Meta cloud. */
public class FileViewerPanelService extends PanelService {
    @Override
    protected List<ShellFeature> features() {
        return PanelFeatures.files();
    }
}
