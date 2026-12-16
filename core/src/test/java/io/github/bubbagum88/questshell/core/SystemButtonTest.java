package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.*;

import org.junit.Test;

public class SystemButtonTest {
    @Test public void startShellWithControllers() {
        SystemButton b = SystemButton.parse("start_shell", "controllers");
        assertEquals(SystemButton.Command.START_SHELL, b.command);
        assertEquals(SystemButton.Input.CONTROLLERS, b.input);
        assertEquals("systemux://home", b.link());
    }

    @Test public void startAuiWithHandsInAnyOrder() {
        SystemButton b = SystemButton.parse(null, "hands", "start_aui");
        assertEquals(SystemButton.Command.START_AUI, b.command);
        assertEquals(SystemButton.Input.HANDS, b.input);
        assertEquals("systemux://quick_settings", b.link());
    }

    @Test public void confirmQuitWinsOverStartAui() {
        SystemButton b = SystemButton.parse("start_aui", "confirmQuit");
        assertEquals(SystemButton.Command.CONFIRM_QUIT, b.command);
        assertEquals("systemux://quick_settings", b.link());
    }

    @Test public void nothingRecognisedGivesNoLink() {
        SystemButton b = SystemButton.parse("systemux://library", "x");
        assertEquals(SystemButton.Command.NONE, b.command);
        assertEquals(SystemButton.Input.UNKNOWN, b.input);
        assertNull(b.link());
        assertNull(SystemButton.parse((String[]) null).link());
    }

    @Test public void wordsAreTrimmed() {
        assertEquals(SystemButton.Command.START_SHELL, SystemButton.parse(" start_shell ").command);
    }
}
