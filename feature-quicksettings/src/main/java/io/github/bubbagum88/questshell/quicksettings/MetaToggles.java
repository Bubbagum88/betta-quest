package io.github.bubbagum88.questshell.quicksettings;

import io.github.bubbagum88.questshell.core.MetaPreferences;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The stock quick-settings toggles whose state is in Meta's settings store
 * (spec 14): mic mute, do not disturb and hand tracking. Read and set as
 * root with {@code oculuspreferences}; whether these keys take a write that
 * way is a headset check (spec 14, checks 1 to 3). Pure Java.
 */
final class MetaToggles {
    private MetaToggles() {}

    static final class Toggle {
        final String label;
        final String key;

        Toggle(String label, String key) {
            this.label = label;
            this.key = key;
        }

        /** True / false for a stored value, or null if it is neither. */
        Boolean isOn(Map<String, String> values) {
            String v = values.get(key);
            if (v == null) return null;
            if (v.equalsIgnoreCase("true") || v.equals("1")) return true;
            if (v.equalsIgnoreCase("false") || v.equals("0")) return false;
            return null;
        }

        /** The commands that set it. Turning do not disturb off also clears its immersive twin. */
        List<String> setCommands(boolean on) {
            List<String> out = new ArrayList<>();
            out.add(MetaPreferences.setCommand(key, on ? "true" : "false"));
            if (key.equals(DND) && !on) out.add(MetaPreferences.setCommand(IMMERSIVE_DND, "false"));
            return out;
        }
    }

    static final String DND = "do_not_disturb";
    static final String IMMERSIVE_DND = "immersive_do_not_disturb";

    static final Toggle[] ALL = {
            new Toggle("Mic off", "mic_muted"),
            new Toggle("Do not disturb", DND),
            new Toggle("Hand tracking", "hand_tracking_enabled"),
    };

    static String readCommand() {
        String[] keys = new String[ALL.length];
        for (int i = 0; i < ALL.length; i++) keys[i] = ALL[i].key;
        return MetaPreferences.getCommand(keys);
    }
}
