package io.github.bubbagum88.questshell.quicksettings;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class RadiosTest {
    @Test
    public void buildsTheHelperLines() {
        assertArrayEquals(new String[] {"get wifi", "get bluetooth", "get adbwifi"}, Radios.readCommands());
        assertEquals("wifi on", Radios.ALL[0].setCommand(true));
        assertEquals("adbwifi off", Radios.ALL[2].setCommand(false));
    }

    @Test
    public void readsAnswers() {
        Radios.Radio adb = Radios.ALL[2];
        assertTrue(adb.isOn("ok on 192.168.1.2 5555"));
        assertTrue(Radios.ALL[0].isOn("ok on"));
        assertFalse(adb.isOn("ok off - -"));
        assertFalse(adb.isOn("ok onward"));
        assertFalse(adb.isOn("err no"));
        assertFalse(adb.isOn(null));
        assertTrue(adb.known("ok off - -"));
        assertFalse(adb.known("err no"));
    }
}
