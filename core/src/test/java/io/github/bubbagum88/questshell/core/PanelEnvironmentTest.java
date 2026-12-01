package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;

import java.util.HashMap;
import java.util.Map;

import org.junit.Test;

public class PanelEnvironmentTest {
    private static Map<String, String> env(String... pairs) {
        Map<String, String> m = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) m.put(pairs[i], pairs[i + 1]);
        return m;
    }

    @Test
    public void emptyGivesDefaults() {
        PanelEnvironment e = PanelEnvironment.parse(env());
        assertEquals(1f, e.scale, 0f);
        assertEquals(160, e.density);
        assertEquals(0, e.widthPx);
        assertEquals(0, e.heightPx);
    }

    @Test
    public void scalesMultiply() {
        PanelEnvironment e = PanelEnvironment.parse(env(
                "_oc_shell_render_scale", "1.5", "panelScreenScale", "2"));
        assertEquals(3f, e.scale, 1e-6f);
    }

    @Test
    public void readsDensityAndSize() {
        PanelEnvironment e = PanelEnvironment.parse(env(
                "panelDensity", "240", "panelActivityWidthPx", "1280", "panelActivityHeightPx", "800"));
        assertEquals(240, e.density);
        assertEquals(1280, e.widthPx);
        assertEquals(800, e.heightPx);
    }

    @Test
    public void badOrNonPositiveNumbersFallBack() {
        PanelEnvironment e = PanelEnvironment.parse(env(
                "_oc_shell_render_scale", "abc", "panelScreenScale", "0",
                "panelDensity", "-5", "panelActivityWidthPx", ""));
        assertEquals(1f, e.scale, 0f);
        assertEquals(160, e.density);
        assertEquals(0, e.widthPx);
    }
}
