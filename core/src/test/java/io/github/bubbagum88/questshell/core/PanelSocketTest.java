package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;

import org.junit.Test;

public class PanelSocketTest {
    @Test
    public void eachCommandEndsInOneNul() {
        assertArrayEquals("a b\0c\0".getBytes(StandardCharsets.UTF_8),
                PanelSocket.frame("a b", "c"));
    }

    @Test
    public void startupSizesMainLayer() {
        assertArrayEquals(new String[] {
                "configure 3 1024 640 0 0 0",
                "layerResize #main 1024 640 0 0",
                "layerVisibility #main 1",
        }, PanelSocket.startup(1024, 640));
    }

    @Test
    public void layerCommandsResizeAndShowMain() {
        assertArrayEquals(new String[] {
                "layerResize #main 1024 640 0 0",
                "layerVisibility #main 1",
        }, PanelSocket.layer(1024, 640));
    }

    @Test
    public void hiddenPanelSizesMainButKeepsItHidden() {
        assertArrayEquals(new String[] {
                "configure 3 400 300 0 0 0",
                "layerResize #main 400 300 0 0",
                "layerVisibility #main 0",
        }, PanelSocket.startup(400, 300, false));
        assertArrayEquals(new String[] {
                "layerResize #main 400 300 0 0",
                "layerVisibility #main 0",
        }, PanelSocket.layer(400, 300, false));
    }

    @Test
    public void inputReplyIsChosenByName() {
        org.junit.Assert.assertEquals("layerWaitForUpdate #main", PanelSocket.inputReply("wait"));
        org.junit.Assert.assertEquals("layerWaitForUpdate #main", PanelSocket.inputReply("anything"));
        org.junit.Assert.assertEquals("layerVisibility #main 1", PanelSocket.inputReply("visibility"));
    }

    @Test
    public void inputWordsAreRecognised() {
        assertTrue(PanelSocket.isInput("inputFrame {\"devices\":[]}"));
        assertTrue(PanelSocket.isInput("layeredInput #main 0.0 1.0 0 12 0.0 0.0 0.0"));
        assertFalse(PanelSocket.isInput("focusStateChanged {\"inputFocus\":true}"));
        assertFalse(PanelSocket.isInput("inputFrameX"));
    }
}
