package io.github.bubbagum88.questshell.settings;

import io.github.bubbagum88.questshell.core.AndroidSettings;

import java.util.function.Function;

/**
 * One setting on LineageOS: how to read it, how to write it, and what the
 * user may pick. Reads and writes are helper lines (core {@code Helper}),
 * never shell text. Pure Java, so the catalogue is tested without a device.
 */
final class SettingItem {
    /** The id spec 24 gives the stock item this replaces, or "" for one stock doesn't have. */
    final String id;
    final String title;
    final String note;
    /** The helper line that reads it. */
    final String readCommand;
    /** Switch (two values) or drop-down. */
    final boolean toggle;
    /** For a drop-down the choices; for a switch {on, off} values with labels unused. */
    final RootOptions.Option[] options;
    /** What a missing value means (a setting never touched). */
    final String unset;
    private final Function<String, String> write;
    private final Function<String, String> parse;

    private SettingItem(String id, String title, String note, String readCommand, boolean toggle,
                        RootOptions.Option[] options, String unset,
                        Function<String, String> write, Function<String, String> parse) {
        this.id = id;
        this.title = title;
        this.note = note;
        this.readCommand = readCommand;
        this.toggle = toggle;
        this.options = options;
        this.unset = unset;
        this.write = write;
        this.parse = parse;
    }

    /** The helper line that sets {@code value}. */
    String writeCommand(String value) {
        return write.apply(value);
    }

    /** The value in a helper answer, or {@link #unset} when it has none. */
    String value(String answer) {
        String v = parse.apply(answer);
        return v == null ? unset : v;
    }

    /** A switch on an Android setting: "1" is on, "0" is off. */
    static SettingItem androidToggle(String id, String title, String note, String table, String key,
                                     boolean defaultOn) {
        return android(id, title, note, table, key, true, new RootOptions.Option[0], defaultOn ? "1" : "0");
    }

    /** A drop-down on an Android setting. */
    static SettingItem androidChoice(String id, String title, String note, String table, String key,
                                     String unset, RootOptions.Option... options) {
        return android(id, title, note, table, key, false, options, unset);
    }

    private static SettingItem android(String id, String title, String note, String table, String key,
                                       boolean toggle, RootOptions.Option[] options, String unset) {
        String read = AndroidSettings.getCommand(table, key);   // throws for a key not on the list
        return new SettingItem(id, title, note, read, toggle, options, unset,
                value -> AndroidSettings.putCommand(table, key, value), AndroidSettings::parseValue);
    }

    /**
     * A switch the helper has its own command for ({@code wifi on}): reads
     * with {@code get NAME}, which answers "on" or "off".
     */
    static SettingItem helperToggle(String id, String title, String note, String name) {
        return new SettingItem(id, title, note, "get " + name, true, new RootOptions.Option[0], "off",
                value -> name + " " + value, SettingItem::answerWord);
    }

    /** A drop-down the helper has its own command for ({@code theme night}). */
    static SettingItem helperChoice(String id, String title, String note, String name, String unset,
                                    RootOptions.Option... options) {
        return new SettingItem(id, title, note, "get " + name, false, options, unset,
                value -> name + " " + value, SettingItem::answerWord);
    }

    /** The first word after "ok" (a helper answer may carry more after it). */
    private static String answerWord(String answer) {
        if (answer == null || !answer.startsWith("ok")) return null;
        String v = answer.substring(2).trim();
        String word = v.isEmpty() ? null : v.split(" ")[0];
        return "-".equals(word) ? null : word;   // "-" is the helper's "nothing saved"
    }

    /** What follows the first word of a helper answer (adb over Wi-Fi's "IP PORT"), or "". */
    static String rest(String answer) {
        if (answer == null || !answer.startsWith("ok")) return "";
        String v = answer.substring(2).trim();
        int space = v.indexOf(' ');
        return space < 0 ? "" : v.substring(space + 1).trim();
    }

    /** The line shown under an item for this answer; "" for none. */
    String detail(String answer) {
        if (!readCommand.equals("get adbwifi")) return "";
        String[] p = rest(answer).split(" ");
        if (!isOn(answer)) return "";
        if (p.length < 2 || p[0].equals("-")) return "On, but the headset has no Wi-Fi address yet. Join a network to connect.";
        return "Connect with: adb connect " + p[0] + ":" + p[1];
    }

    /** Switch values: Android's settings use 1 and 0, the helper's own commands on and off. */
    String onValue() { return readCommand.startsWith("setting") ? "1" : "on"; }
    String offValue() { return readCommand.startsWith("setting") ? "0" : "off"; }

    /** True when {@code answer} says the switch is on. */
    boolean isOn(String answer) {
        return value(answer).equals(onValue());
    }

    /** Index of the option whose value is in {@code answer}, or -1. */
    int selected(String answer) {
        return RootOptions.indexOf(options, value(answer));
    }
}
