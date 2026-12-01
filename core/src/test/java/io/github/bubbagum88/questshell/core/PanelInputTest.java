package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class PanelInputTest {
    @Test
    public void fractionsBecomePixels() {
        assertEquals(512f, PanelInput.toPixels(0.5, 1024), 0.001f);
        assertEquals(0f, PanelInput.toPixels(0, 640), 0.001f);
        assertEquals(640f, PanelInput.toPixels(1, 640), 0.001f);
    }

    @Test
    public void largerValuesArePixels() {
        assertEquals(300f, PanelInput.toPixels(300, 1024), 0.001f);
    }
}
