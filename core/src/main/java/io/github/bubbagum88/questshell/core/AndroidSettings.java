package io.github.bubbagum88.questshell.core;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The Android system settings Betta's Settings may read and write on
 * LineageOS, and the helper commands for them. Pure Java: Settings builds
 * commands here, and the root helper checks every request against the same
 * table before it runs anything, so no free text reaches a shell.
 *
 * <p>Each row is one allowed key: its table (system, global or secure), and
 * a pattern its value must match. Anything not listed is refused.
 */
public final class AndroidSettings {
    private AndroidSettings() {}

    /** One allowed setting. */
    public static final class Key {
        public final String table;
        public final String name;
        /** Regular expression the whole value must match. */
        final String valuePattern;

        Key(String table, String name, String valuePattern) {
            this.table = table;
            this.name = name;
            this.valuePattern = valuePattern;
        }
    }

    private static final String BOOL = "[01]";
    private static final Map<String, Key> KEYS = new LinkedHashMap<>();

    private static void allow(String table, String name, String pattern) {
        KEYS.put(table + "/" + name, new Key(table, name, pattern));
    }

    static {
        // Display and text (spec 25). font_scale is Android's own text size.
        allow("system", "font_scale", "(0\\.[0-9]{1,2}|1(\\.[0-9]{1,2})?|2(\\.0{1,2})?)");
        allow("system", "screen_off_timeout", "[0-9]{4,8}");
        allow("secure", "accessibility_display_daltonizer_enabled", BOOL);
        allow("secure", "accessibility_display_daltonizer", "-?[0-9]{1,2}");
        allow("secure", "accessibility_display_inversion_enabled", BOOL);
        // Sound (spec 25, 27).
        allow("system", "master_mono", BOOL);
        allow("system", "master_balance", "-?(0(\\.[0-9]{1,2})?|1(\\.0{1,2})?)");
        allow("system", "sound_effects_enabled", BOOL);
        // Time and region (spec 27).
        allow("system", "time_12_24", "12|24");
        allow("global", "auto_time", BOOL);
        allow("global", "auto_time_zone", BOOL);
        // Power (spec 27): Android's keep-awake-while-charging bitmask.
        allow("global", "stay_on_while_plugged_in", "[0-7]");
        // Night light (spec 14, 25): Android's night display.
        allow("secure", "night_display_activated", BOOL);
        allow("secure", "night_display_auto_mode", "[0-2]");
        allow("secure", "night_display_color_temperature", "[0-9]{4}");
        // Do not disturb (spec 27): 0 off, 1 priority only, 2 total silence, 3 alarms only.
        allow("global", "zen_mode", "[0-3]");
        // Developer (spec 27).
        allow("global", "adb_enabled", BOOL);
    }

    /** Every allowed key, in table order. */
    public static java.util.List<Key> all() {
        return java.util.Collections.unmodifiableList(new java.util.ArrayList<>(KEYS.values()));
    }

    /** The allowed key, or null. */
    public static Key find(String table, String name) {
        return KEYS.get(table + "/" + name);
    }

    /** Why {@code value} can't be put into {@code table}/{@code name}, or null if it can. */
    public static String check(String table, String name, String value) {
        Key key = find(table, name);
        if (key == null) return "setting not allowed: " + table + "/" + name;
        if (value != null && !value.matches(key.valuePattern)) return "bad value for " + name;
        return null;
    }

    /** The helper line that reads a setting: {@code setting get TABLE KEY}. */
    public static String getCommand(String table, String name) {
        String why = check(table, name, null);
        if (why != null) throw new IllegalArgumentException(why);
        return "setting get " + table + " " + name;
    }

    /** The helper line that writes one: {@code setting put TABLE KEY VALUE}. */
    public static String putCommand(String table, String name, String value) {
        String why = check(table, name, value);
        if (why != null) throw new IllegalArgumentException(why);
        return "setting put " + table + " " + name + " " + value;
    }

    /**
     * The value in a helper answer ({@code ok VALUE}), or null when the
     * answer is an error, missing, or the setting is unset ({@code null}).
     */
    public static String parseValue(String answer) {
        if (answer == null || !answer.startsWith("ok")) return null;
        String value = answer.substring(2).trim();
        return value.isEmpty() || value.equals("null") ? null : value;
    }
}
