package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;

import java.util.Map;

import org.junit.Test;

public class MetaPreferencesTest {
    @Test
    public void buildsGetAndSetCommands() {
        assertEquals("oculuspreferences --getc mic_muted do_not_disturb",
                MetaPreferences.getCommand("mic_muted", "do_not_disturb"));
        assertEquals("oculuspreferences --setc mic_muted true",
                MetaPreferences.setCommand("mic_muted", "true"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void refusesAnythingButPlainWords() {
        MetaPreferences.setCommand("mic_muted", "true; reboot");
    }

    @Test
    public void parsesRetrievedLinesAndDropsQuotes() {
        Map<String, String> v = MetaPreferences.parse(
                "[telemetry_state : \"on\"] retrieved successfully\nnoise\n[mic_muted : false] retrieved successfully\n");
        assertEquals("on", v.get("telemetry_state"));
        assertEquals("false", v.get("mic_muted"));
        assertEquals(2, v.size());
    }

    @Test
    public void jsonValueIsSingleQuotedAndNumbersOnly() {
        assertEquals("oculuspreferences --setc controller_key_mapping '{\"0\":1}'",
                MetaPreferences.setJsonCommand("controller_key_mapping", "{\"0\":1}"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void jsonValueRefusesQuotesBreakingOut() {
        MetaPreferences.setJsonCommand("controller_key_mapping", "{}'; reboot; '");
    }
}
