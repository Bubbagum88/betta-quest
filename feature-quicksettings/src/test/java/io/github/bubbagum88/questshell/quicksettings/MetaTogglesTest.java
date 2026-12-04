package io.github.bubbagum88.questshell.quicksettings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import org.junit.Test;

public class MetaTogglesTest {
    private static MetaToggles.Toggle find(String key) {
        for (MetaToggles.Toggle t : MetaToggles.ALL) if (t.key.equals(key)) return t;
        throw new AssertionError(key);
    }

    @Test
    public void readsAllThreeKeysInOneCall() {
        assertEquals("oculuspreferences --getc mic_muted do_not_disturb hand_tracking_enabled",
                MetaToggles.readCommand());
    }

    @Test
    public void storedValuesBecomeOnOrOff() {
        Map<String, String> v = new HashMap<>();
        v.put("mic_muted", "true");
        v.put("do_not_disturb", "0");
        v.put("hand_tracking_enabled", "maybe");
        assertEquals(Boolean.TRUE, find("mic_muted").isOn(v));
        assertEquals(Boolean.FALSE, find("do_not_disturb").isOn(v));
        assertNull(find("hand_tracking_enabled").isOn(v));
        assertNull(find("mic_muted").isOn(Collections.emptyMap()));
    }

    @Test
    public void turningDoNotDisturbOffAlsoClearsTheImmersiveOne() {
        assertEquals(Arrays.asList(
                "oculuspreferences --setc do_not_disturb false",
                "oculuspreferences --setc immersive_do_not_disturb false"),
                find("do_not_disturb").setCommands(false));
        assertEquals(Collections.singletonList("oculuspreferences --setc do_not_disturb true"),
                find("do_not_disturb").setCommands(true));
        assertEquals(Collections.singletonList("oculuspreferences --setc mic_muted false"),
                find("mic_muted").setCommands(false));
    }
}
