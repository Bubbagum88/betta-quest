package io.github.bubbagum88.questshell.service.ime;

import static io.github.bubbagum88.questshell.service.ime.ImeRules.Op.*;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import io.github.bubbagum88.questshell.core.services.Keyboard;

/** Each case is a rule of spec 30 (stock VrShell's input method, v50). */
public class ImeRulesTest {
    // Android's composed values: class | variation.
    private static final int TEXT = 0x1, EMAIL = 0x21, PASSWORD = 0x81, VISIBLE_PASSWORD = 0x91,
            WEB_PASSWORD = 0xe1, NUMBER = 0x2, NUMBER_PASSWORD = 0x12, PHONE = 0x3,
            MULTI_LINE = 0x20001, NO_SUGGESTIONS = 0x80001;

    @Test public void inputTypes() {
        assertEquals("TEXT_DEFAULT", ImeRules.inputType(TEXT));
        assertEquals("EMAIL_DEFAULT", ImeRules.inputType(EMAIL));
        assertEquals("PASSWORD", ImeRules.inputType(PASSWORD));
        assertEquals("PASSWORD", ImeRules.inputType(VISIBLE_PASSWORD));
        assertEquals("PASSWORD", ImeRules.inputType(WEB_PASSWORD));
        assertEquals("PASSWORD", ImeRules.inputType(NUMBER_PASSWORD));
        assertEquals("NUMBER_DEFAULT", ImeRules.inputType(NUMBER));
        assertEquals("PHONE_DEFAULT", ImeRules.inputType(PHONE));
        assertEquals("TEXT_DEFAULT", ImeRules.inputType(0));
    }

    @Test public void actionTypes() {
        assertEquals("GO", ImeRules.actionType(TEXT, 2));
        assertEquals("SEARCH", ImeRules.actionType(TEXT, 3));
        assertEquals("SEND", ImeRules.actionType(TEXT, 4));
        assertEquals("NEXT", ImeRules.actionType(TEXT, 5));
        assertEquals("DONE", ImeRules.actionType(TEXT, 6));
        assertEquals("DONE", ImeRules.actionType(TEXT, 0));
        assertEquals("NEWLINE", ImeRules.actionType(MULTI_LINE, 3));
    }

    @Test public void typeAhead() {
        assertTrue(ImeRules.typeAheadDisabled(NO_SUGGESTIONS));
        assertTrue(ImeRules.typeAheadDisabled(PASSWORD));
        assertFalse(ImeRules.typeAheadDisabled(TEXT));
    }

    @Test public void textAndCompose() {
        assertArrayEquals(new ImeRules.Op[] {COMMIT}, ImeRules.steps(Keyboard.Action.TEXT, "a", "DONE", false, false));
        assertArrayEquals(new ImeRules.Op[] {COMPOSE}, ImeRules.steps(Keyboard.Action.COMPOSE, "ab", "DONE", false, false));
    }

    @Test public void backspace() {
        assertArrayEquals(new ImeRules.Op[] {DELETE_SELECTION},
                ImeRules.steps(Keyboard.Action.COMMAND, Keyboard.BACKSPACE, "DONE", true, false));
        assertArrayEquals(new ImeRules.Op[] {DELETE_BEFORE},
                ImeRules.steps(Keyboard.Action.COMMAND, Keyboard.BACKSPACE, "DONE", false, true));
        assertArrayEquals(new ImeRules.Op[] {DELETE_KEY},
                ImeRules.steps(Keyboard.Action.COMMAND, Keyboard.BACKSPACE, "DONE", false, false));
    }

    @Test public void actionKey() {
        for (String a : new String[] {"GO", "SEARCH", "SEND", "DONE"})
            assertArrayEquals(a, new ImeRules.Op[] {HIDE, EDITOR_ACTION},
                    ImeRules.steps(Keyboard.Action.COMMAND, Keyboard.ACTION_KEY, a, false, false));
        assertArrayEquals(new ImeRules.Op[] {NEWLINE},
                ImeRules.steps(Keyboard.Action.COMMAND, Keyboard.ACTION_KEY, "NEWLINE", false, false));
        assertEquals(0, ImeRules.steps(Keyboard.Action.COMMAND, Keyboard.ACTION_KEY, "NEXT", false, false).length);
    }

    @Test public void nextAndUnknown() {
        assertArrayEquals(new ImeRules.Op[] {EDITOR_ACTION},
                ImeRules.steps(Keyboard.Action.COMMAND, Keyboard.NEXT, "DONE", false, false));
        assertNull(ImeRules.steps(Keyboard.Action.COMMAND, "TAB", "DONE", false, false));
    }

    @Test public void editorActions() {
        assertEquals(2, ImeRules.editorAction("GO"));
        assertEquals(6, ImeRules.editorAction("DONE"));
        assertEquals(6, ImeRules.editorAction("NEWLINE"));
    }
}
