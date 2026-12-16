package io.github.bubbagum88.questshell.service.quicksettings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

public class QuickSettingsRulesTest {
    @Test public void sliderEnds() {
        assertEquals(0, QuickSettingsRules.toSlider(0, 15));
        assertEquals(255, QuickSettingsRules.toSlider(15, 15));
        assertEquals(0, QuickSettingsRules.fromSlider(0, 15));
        assertEquals(15, QuickSettingsRules.fromSlider(255, 15));
    }

    @Test public void sliderMiddleIsProportional() {
        assertEquals(127, QuickSettingsRules.toSlider(7, 14));
        assertEquals(8, QuickSettingsRules.fromSlider(128, 15)); // 7.53 rounds up
    }

    @Test public void sliderRoundTripsEveryStep() {
        for (int max : new int[] {15, 25, 40}) {
            for (int s = 0; s <= max; s++) {
                assertEquals(s, QuickSettingsRules.fromSlider(QuickSettingsRules.toSlider(s, max), max));
            }
        }
    }

    @Test public void sliderClampsAndNoStream() {
        assertEquals(0, QuickSettingsRules.toSlider(3, 0));
        assertEquals(255, QuickSettingsRules.toSlider(99, 15));
        assertEquals(15, QuickSettingsRules.fromSlider(400, 15));
        assertEquals(0, QuickSettingsRules.fromSlider(-4, 15));
    }

    @Test public void micRule() {
        assertFalse(QuickSettingsRules.micShouldMute(false, false));
        assertTrue(QuickSettingsRules.micShouldMute(true, false));
        assertTrue(QuickSettingsRules.micShouldMute(false, true));
    }

    @Test public void controllerBattery() {
        assertTrue(QuickSettingsRules.controllerBatteryShown(true, false));
        assertFalse(QuickSettingsRules.controllerBatteryShown(true, true));
        assertFalse(QuickSettingsRules.controllerBatteryShown(false, false));
    }

    @Test public void schemaHasStockKeysAsBooleansDefaultFalse() throws Exception {
        JSONObject list = new JSONObject(QuickSettingsRules.schema());
        JSONArray contents = list.getJSONArray("schemas").getJSONObject(0).getJSONArray("contents");
        assertEquals(4, contents.length());
        String[] keys = {"mic_muted", "do_not_disturb", "immersive_do_not_disturb", "hand_tracking_enabled"};
        for (int i = 0; i < keys.length; i++) {
            JSONObject o = contents.getJSONObject(i);
            assertEquals(keys[i], o.getString("key"));
            assertEquals("boolean", o.getString("type"));
            assertEquals("false", o.getString("default"));
        }
    }
}
