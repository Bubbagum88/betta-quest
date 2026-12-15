package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class AndroidSettingsTest {
    @Test
    public void buildsGetAndPutCommands() {
        assertEquals("setting get system master_mono", AndroidSettings.getCommand("system", "master_mono"));
        assertEquals("setting put global auto_time 1", AndroidSettings.putCommand("global", "auto_time", "1"));
        assertEquals("setting put system master_balance -0.5",
                AndroidSettings.putCommand("system", "master_balance", "-0.5"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void refusesAKeyNotOnTheList() {
        AndroidSettings.putCommand("global", "development_settings_enabled", "1");
    }

    @Test(expected = IllegalArgumentException.class)
    public void refusesTheRightKeyInTheWrongTable() {
        AndroidSettings.getCommand("secure", "master_mono");
    }

    @Test
    public void refusesValuesThatAreMoreThanTheSettingTakes() {
        assertNotNull(AndroidSettings.check("system", "master_mono", "2"));
        assertNotNull(AndroidSettings.check("system", "master_mono", "1; reboot"));
        assertNotNull(AndroidSettings.check("system", "time_12_24", "13"));
        assertNotNull(AndroidSettings.check("system", "master_balance", "1.5"));
        assertNotNull(AndroidSettings.check("system", "font_scale", "3.0"));
        assertNull(AndroidSettings.check("system", "font_scale", "1.15"));
        assertNull(AndroidSettings.check("system", "time_12_24", "24"));
        assertNull(AndroidSettings.check("system", "screen_off_timeout", "60000"));
    }

    @Test
    public void readsTheValueFromAnAnswer() {
        assertEquals("1", AndroidSettings.parseValue("ok 1"));
        assertEquals("-0.5", AndroidSettings.parseValue("ok -0.5"));
        assertNull(AndroidSettings.parseValue("ok null"));
        assertNull(AndroidSettings.parseValue("ok"));
        assertNull(AndroidSettings.parseValue("err no"));
        assertNull(AndroidSettings.parseValue(null));
    }
}
