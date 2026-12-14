package io.github.bubbagum88.questshell;

import io.github.bubbagum88.questshell.core.ShellFeature;
import java.util.List;

public class ContextMenuPanelService extends PanelService {
    @Override protected int getDefaultWidth() { return 340; }
    @Override protected int getDefaultHeight() { return 460; }
    @Override protected List<ShellFeature> features() { return PanelFeatures.appMenu(); }
}
