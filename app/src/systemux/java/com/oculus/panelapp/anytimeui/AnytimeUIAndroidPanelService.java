package com.oculus.panelapp.anytimeui;

import android.content.Intent;
import android.view.Surface;

import io.github.bubbagum88.questshell.PanelFeatures;
import io.github.bubbagum88.questshell.PanelService;
import io.github.bubbagum88.questshell.TooltipLayer;
import io.github.bubbagum88.questshell.core.PanelEnvironment;
import io.github.bubbagum88.questshell.core.ShellFeature;
import io.github.bubbagum88.questshell.core.VrTooltips;

import java.util.List;
import java.util.Map;

/** Betta's stand-in for the SystemUX panel VrShell knows by this name (generated stub). */
public class AnytimeUIAndroidPanelService extends PanelService {
    private TooltipLayer tooltip;

    @Override protected int getDefaultWidth() { return 1079; }
    @Override protected int getDefaultHeight() { return 68; }

    @Override
    protected List<ShellFeature> features() {
        return PanelFeatures.dock();
    }

    @Override
    public void onExtraSurfaces(Map<String, Surface> extra, PanelEnvironment environment) {
        super.onExtraSurfaces(extra, environment);
        Surface tooltip = extra.get("tooltip");
        if (tooltip != null) {
            if (this.tooltip == null) this.tooltip = new TooltipLayer(this, this);
            this.tooltip.setSurface(tooltip, environment);
        }
    }

    @Override
    public void onCommand(String command) {
        if (tooltip != null && tooltip.onCommand(command)) return;
        if ("barVisibility 0".equals(command) || "background".equals(command)) {
            VrTooltips.hide(this::sendCommand);
            if (tooltip != null) tooltip.hide();
        }
        super.onCommand(command);
    }

    @Override
    public boolean onUnbind(Intent intent) {
        if (tooltip != null) tooltip.destroy();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        if (tooltip != null) tooltip.destroy();
        super.onDestroy();
    }
}
