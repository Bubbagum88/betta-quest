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
    public void startupIsStocksHiddenBringUpWithShapeOne() {
        assertArrayEquals(new String[] {
                "layerVisibility #main 0",
                "layerResize #main 1024 640 1 0",
                "layerHittestable #main 1",
                "layerCursor #main 1 default",
                "layerTranslateInPanelSpace #main 0.000000 0.000000",
                "layerScaleDensity #main 1.000000",
                "cursor 1.0",
                "nop",
        }, PanelSocket.startup(1024, 640));
    }

    @Test
    public void shownMakesMainVisibleAndSaysLoadingComplete() {
        assertArrayEquals(new String[] {"layerVisibility #main 1", "loading complete", "nop"},
                PanelSocket.shown());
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
