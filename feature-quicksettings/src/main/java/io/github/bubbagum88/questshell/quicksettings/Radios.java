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
        /** The helper's word for it: {@code get NAME}, {@code NAME on|off}. */
        final String name;

        Radio(String label, String name) {
            this.label = label;
            this.name = name;
        }

        String readCommand() { return "get " + name; }

        String setCommand(boolean on) { return name + (on ? " on" : " off"); }

        /** True for an answer like "ok on" or "ok on 192.168.1.2 5555". */
        boolean isOn(String answer) {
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
    };

    static String[] readCommands() {
        String[] out = new String[ALL.length];
        for (int i = 0; i < out.length; i++) out[i] = ALL[i].readCommand();
        return out;
    }
}
