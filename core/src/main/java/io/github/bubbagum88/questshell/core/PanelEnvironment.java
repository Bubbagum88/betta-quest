package io.github.bubbagum88.questshell.core;

import android.os.Bundle;

import java.util.HashMap;
import java.util.Map;

/**
 * The launch environment VrShell sends a panel (spec 11, "The launch
 * environment"): string pairs. Scale is render scale times screen scale
 * (each 1 when missing), density defaults to 160, and a panel activity also
 * gets its size in pixels (0 when missing).
 */
public final class PanelEnvironment {
    static final String RENDER_SCALE = "_oc_shell_render_scale";
    static final String SCREEN_SCALE = "panelScreenScale";
    static final String DENSITY = "panelDensity";
    static final String WIDTH = "panelActivityWidthPx";
    static final String HEIGHT = "panelActivityHeightPx";

    public final float scale;
    public final int density;
    public final int widthPx;
    public final int heightPx;

    PanelEnvironment(float scale, int density, int widthPx, int heightPx) {
        this.scale = scale;
        this.density = density;
        this.widthPx = widthPx;
        this.heightPx = heightPx;
    }

    static PanelEnvironment from(Bundle bundle) {
        Map<String, String> values = new HashMap<>();
        for (String key : bundle.keySet()) {
            Object value = bundle.get(key);
            if (value != null) values.put(key, String.valueOf(value));
        }
        return parse(values);
    }

    /** Pure parse, for tests. Bad numbers count as missing. */
    static PanelEnvironment parse(Map<String, String> values) {
        float scale = positive(number(values.get(RENDER_SCALE)), 1f)
                * positive(number(values.get(SCREEN_SCALE)), 1f);
        int density = (int) positive(number(values.get(DENSITY)), 160f);
        int width = (int) positive(number(values.get(WIDTH)), 0f);
        int height = (int) positive(number(values.get(HEIGHT)), 0f);
        return new PanelEnvironment(scale, density, width, height);
    }

    private static float number(String text) {
        if (text == null) return Float.NaN;
        try {
            return Float.parseFloat(text.trim());
        } catch (NumberFormatException e) {
            return Float.NaN;
        }
    }

    private static float positive(float value, float fallback) {
        return value > 0 ? value : fallback;
    }

    @Override
    public String toString() {
        return "scale " + scale + ", density " + density + ", " + widthPx + "x" + heightPx + " px";
    }
}
