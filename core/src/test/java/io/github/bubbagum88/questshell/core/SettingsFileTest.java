package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.Test;

public class SettingsFileTest {
    @Test
    public void writesOnlyThePortableKeysThatHaveAValue() {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("system/font_scale", "1.15");
        values.put("global/adb_enabled", "1");
        values.put("secure/night_display_activated", null);
        String text = SettingsFile.write(values);
        assertTrue(text.startsWith(SettingsFile.HEADER + "\n"));
        assertTrue(text.contains("system/font_scale=1.15\n"));
        assertFalse(text.contains("adb_enabled"));
        assertFalse(text.contains("night_display_activated"));
    }

    @Test
    public void whatIsWrittenReadsBack() {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("system/font_scale", "1.3");
        values.put("global/zen_mode", "2");
        SettingsFile.Parsed parsed = SettingsFile.parse(SettingsFile.write(values));
        assertEquals(values, parsed.accepted);
        assertTrue(parsed.rejected.isEmpty());
    }

    @Test
    public void importRefusesWhatSettingsItselfWouldRefuse() {
        SettingsFile.Parsed parsed = SettingsFile.parse(
                "# comment\n\nsystem/font_scale=1.15\n"
                + "global/adb_enabled=0\n"          // never imported
                + "global/development_settings_enabled=1\n"  // not on the list
                + "system/master_mono=2\n"           // value out of range
                + "secure/master_mono=1\n"           // wrong table
                + "system/time_12_24=24; reboot\n"   // junk after a value
                + "no equals sign\n");
        assertEquals(1, parsed.accepted.size());
        assertEquals("1.15", parsed.accepted.get("system/font_scale"));
        assertEquals(6, parsed.rejected.size());
    }

    @Test
    public void toleratesWindowsLineEndingsAndSpaces() {
        SettingsFile.Parsed parsed = SettingsFile.parse("system/time_12_24 = 12\r\nglobal/auto_time=1\r\n");
        assertEquals("12", parsed.accepted.get("system/time_12_24"));
        assertEquals("1", parsed.accepted.get("global/auto_time"));
    }

    @Test
    public void importBecomesPutCommands() {
        SettingsFile.Parsed parsed = SettingsFile.parse("global/auto_time=0\nsystem/font_scale=1.0\n");
        assertEquals(java.util.Arrays.asList("setting put global auto_time 0", "setting put system font_scale 1.0"),
                SettingsFile.putCommands(parsed));
    }

    @Test
    public void nullAndEmptyTextAreHarmless() {
        assertTrue(SettingsFile.parse(null).accepted.isEmpty());
        assertTrue(SettingsFile.parse("").rejected.isEmpty());
    }
}
