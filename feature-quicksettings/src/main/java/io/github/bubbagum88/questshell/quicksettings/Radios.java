package io.github.bubbagum88.questshell.quicksettings;

/**
 * The quick-settings switches Betta drives through its root helper on
 * LineageOS (spec 14, spec 03): Wi-Fi, Bluetooth and wireless debugging.
 * Pure Java: names, helper lines and answer reading.
 */
final class Radios {
    private Radios() {}

    static final class Radio {
        final String label;
        private final String read;
        private final String setOn;
        private final String setOff;
        /** An Android setting: on when the value is not this one ("ok 0" is off). Null: the helper's on/off words. */
        private final String offValue;

        /** A switch the helper has its own word for: {@code get NAME}, {@code NAME on|off}. */
        Radio(String label, String name) {
            this(label, "get " + name, name + " on", name + " off", null);
        }

        private Radio(String label, String read, String setOn, String setOff, String offValue) {
            this.label = label;
            this.read = read;
            this.setOn = setOn;
            this.setOff = setOff;
            this.offValue = offValue;
        }

        /** A switch on an Android setting: {@code onValue} turns it on, {@code offValue} off. */
        static Radio android(String label, String table, String key, String onValue, String offValue) {
            return new Radio(label, "setting get " + table + " " + key,
                    "setting put " + table + " " + key + " " + onValue,
                    "setting put " + table + " " + key + " " + offValue, offValue);
        }

        String readCommand() { return read; }

        String setCommand(boolean on) { return on ? setOn : setOff; }

        /** True for an answer like "ok on" or "ok on 192.168.1.2 5555" (Android setting: any value but off). */
        boolean isOn(String answer) {
            if (offValue != null) {
                return answer != null && answer.startsWith("ok ") && !answer.substring(3).trim().equals(offValue)
                        && !answer.substring(3).trim().equals("null");
            }
            return answer != null && (answer.equals("ok on") || answer.startsWith("ok on "));
        }

        /** True when the helper answered at all with "ok ..."; false for an error or no helper. */
        boolean known(String answer) {
            return answer != null && answer.startsWith("ok");
        }
    }

    static final Radio[] ALL = {
            new Radio("Wi-Fi", "wifi"),
            new Radio("Bluetooth", "bluetooth"),
            new Radio("Wireless debugging", "adbwifi"),
            Radio.android("Do not disturb", "global", "zen_mode", "1", "0"),
            Radio.android("Night light", "secure", "night_display_activated", "1", "0"),
    };

    static String[] readCommands() {
        String[] out = new String[ALL.length];
        for (int i = 0; i < out.length; i++) out[i] = ALL[i].readCommand();
        return out;
    }
}
