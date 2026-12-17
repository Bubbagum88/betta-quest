package io.github.bubbagum88.questshell.settings;

import io.github.bubbagum88.questshell.core.AndroidSettings;
import io.github.bubbagum88.questshell.core.Locales;
import io.github.bubbagum88.questshell.core.TimeZones;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static io.github.bubbagum88.questshell.settings.RootOptions.Option;

/**
 * The stock Settings items Betta keeps on LineageOS and can do with Android
 * alone (quest1-DECOMP specs 24 to 27), grouped into the sections they show
 * in. Each item's {@code id} is the stock id from spec 24, so deep links and
 * the ids stay the same; docs/SETTINGS-LINEAGE.md says what happens to every
 * other item. Pure Java.
 */
final class SettingCatalogue {
    private SettingCatalogue() {}

    /** One section: where it goes and what is in it. */
    static final class Group {
        final String page;
        final String id;
        final String title;
        final String[] keywords;
        final List<SettingItem> items;

        Group(String page, String id, String title, String[] keywords, SettingItem... items) {
            this.page = page;
            this.id = id;
            this.title = title;
            this.keywords = keywords;
            this.items = Collections.unmodifiableList(Arrays.asList(items));
        }
    }

    private static final Option[] TEXT_SIZES = {
            new Option("Small", "0.85"), new Option("Medium", "1.0"), new Option("Large", "1.15"),
            new Option("Extra large", "1.3"), new Option("Largest", "1.5"),
    };

    /** Spec 27's auto sleep list, in milliseconds (Android's unit). */
    private static final Option[] SCREEN_OFF = {
            new Option("15 seconds", "15000"), new Option("1 minute", "60000"), new Option("2 minutes", "120000"),
            new Option("3 minutes", "180000"), new Option("5 minutes", "300000"),
            new Option("15 minutes", "900000"), new Option("4 hours", "14400000"),
    };

    private static final Option[] BALANCE = {
            new Option("Left", "-1.0"), new Option("Left a little", "-0.5"), new Option("Centre", "0"),
            new Option("Right a little", "0.5"), new Option("Right", "1.0"),
    };

    /** Android's colour-space correction modes. */
    private static final Option[] FILTERS = {
            new Option("Red-green (deuteranomaly)", "12"), new Option("Red-green (protanomaly)", "11"),
            new Option("Blue-yellow (tritanomaly)", "13"), new Option("Grayscale", "0"),
    };

    private static Option[] localeOptions() {
        Option[] out = new Option[Locales.ALL.length];
        for (int i = 0; i < out.length; i++) out[i] = new Option(Locales.ALL[i][0], Locales.ALL[i][1]);
        return out;
    }

    private static Option[] zoneOptions() {
        Option[] out = new Option[TimeZones.ALL.length];
        for (int i = 0; i < out.length; i++) out[i] = new Option(TimeZones.ALL[i][0], TimeZones.ALL[i][1]);
        return out;
    }

    static List<Group> groups() {
        List<Group> groups = new ArrayList<>();
        groups.add(new Group("network", "wifi", "Wi-Fi", new String[] {"wifi", "wireless", "internet", "network"},
                SettingItem.helperToggle("", "Wi-Fi", "Turns the radio on or off. Joining a network is still done in Android's Wi-Fi page (Apps > Android settings).", "wifi")));
        groups.add(new Group("bluetooth", "power", "Bluetooth", new String[] {"bluetooth", "bt", "radio"},
                SettingItem.helperToggle("", "Bluetooth", "Turns the radio on or off. Pair controllers under Controllers.", "bluetooth")));
        groups.add(new Group("display", "appearance", "Theme and text",
                new String[] {"theme", "dark", "light", "font", "text size", "night"},
                SettingItem.helperChoice("display_theme", "Theme", "Takes effect for apps as they start.", "theme", "day",
                        new Option("Light", "day"), new Option("Dark", "night"), new Option("Automatic", "auto")),
                SettingItem.androidChoice("font_size", "Text size", "Android's own text size; Betta's panels follow it.",
                        "system", "font_scale", "1.0", TEXT_SIZES)));
        groups.add(new Group("display", "nightlight", "Night light",
                new String[] {"night", "warm", "blue light", "eye", "colour temperature"},
                SettingItem.androidToggle("night_shift", "Night light", "Warms the colours.", "secure",
                        "night_display_activated", false),
                SettingItem.androidChoice("night_shift_temperature", "Warmth", "", "secure",
                        "night_display_color_temperature", "2850",
                        new Option("Slightly warm", "4000"), new Option("Warm", "3400"), new Option("Very warm", "2850"),
                        new Option("Extra warm", "2400")),
                SettingItem.androidChoice("", "Schedule", "Automatic uses sunset to sunrise (needs a location).",
                        "secure", "night_display_auto_mode", "0",
                        new Option("Never", "0"), new Option("Custom hours", "1"), new Option("Sunset to sunrise", "2"))));
        // Stock lists these under Accessibility > Vision (TabletNavUtil order read from the decomp).
        groups.add(new Group("accessibility", "colour", "Vision",
                new String[] {"colour", "color", "filter", "accessibility", "colorblind", "invert", "contrast"},
                SettingItem.androidToggle("color_correction", "Colour correction", "", "secure",
                        "accessibility_display_daltonizer_enabled", false),
                SettingItem.androidChoice("color+correction_filter", "Filter", "Used while colour correction is on.",
                        "secure", "accessibility_display_daltonizer", "12", FILTERS),
                SettingItem.androidToggle("", "Invert colours", "", "secure",
                        "accessibility_display_inversion_enabled", false)));
        // Stock lists mono and balance under Accessibility > Hearing; touch sounds stay in Sound.
        groups.add(new Group("accessibility", "hearing", "Hearing",
                new String[] {"mono", "balance", "hearing", "accessibility", "audio"},
                SettingItem.androidToggle("accessibility_mono_audio", "Mono audio", "Plays both ears the same.", "system",
                        "master_mono", false),
                SettingItem.androidChoice("accessibility_audio_balance", "Audio balance", "", "system",
                        "master_balance", "0", BALANCE)));
        groups.add(new Group("sound", "audio", "Sound",
                new String[] {"click", "sound effects", "touch", "audio"},
                SettingItem.androidToggle("", "Touch sounds", "", "system", "sound_effects_enabled", true)));
        // Stock lists Do not disturb under Notifications.
        groups.add(new Group("notifications", "dnd", "Do not disturb",
                new String[] {"dnd", "silence", "quiet", "interrupt", "mute"},
                SettingItem.androidChoice("do_not_disturb", "Do not disturb", "Sets Android's interruption filter.",
                        "global", "zen_mode", "0",
                        new Option("Off", "0"), new Option("Priority only", "1"),
                        new Option("Alarms only", "3"), new Option("Total silence", "2"))));
        groups.add(new Group("power", "screen", "Screen and charging",
                new String[] {"sleep", "timeout", "screen off", "auto sleep", "stay awake", "charging", "plugged"},
                SettingItem.androidChoice("auto_sleep_time", "Screen off after", "", "system", "screen_off_timeout",
                        "60000", SCREEN_OFF),
                SettingItem.androidChoice("", "Stay awake", "Keeps the screen on while charging.", "global",
                        "stay_on_while_plugged_in", "0", new Option("Never", "0"), new Option("While charging", "7"))));
        groups.add(new Group("system", "language", "Language",
                new String[] {"language", "locale", "region", "english", "deutsch"},
                SettingItem.helperChoice("language", "Language",
                        "Applies to apps as they open; some need a restart to follow it.", "locale", "en-US", localeOptions())));
        groups.add(new Group("system", "datetime", "Date and time",
                new String[] {"clock", "24", "hour", "time zone", "timezone", "automatic"},
                SettingItem.androidChoice("24_hour_format", "Clock", "", "system", "time_12_24", "12",
                        new Option("12-hour", "12"), new Option("24-hour", "24")),
                SettingItem.androidToggle("auto_time", "Automatic time", "", "global", "auto_time", true),
                SettingItem.androidToggle("auto_time_zone", "Automatic time zone", "Turn this off to pick a zone below.", "global", "auto_time_zone", true),
                SettingItem.helperChoice("time_zone", "Time zone", "Zones not in this list can be set in Android's Date & time page (Apps > Android settings).", "timezone", "UTC", zoneOptions())));
        groups.add(new Group("system", "developer", "Developer",
                new String[] {"usb", "adb", "debugging", "developer"},
                SettingItem.androidToggle("usb_debugging_toggle", "USB debugging",
                        "Turning this off stops adb over USB and Wi-Fi.", "global", "adb_enabled", true),
                SettingItem.helperToggle("", "Wireless debugging",
                        "Plain adb over Wi-Fi on port 5555. Stays on after a restart. Switching it restarts adb, which drops a USB adb session for a few seconds.",
                        "adbwifi")));
        return groups;
    }

    /** True when every key the catalogue uses is on core's list (a safety net for the tests). */
    static boolean allKeysAllowed() {
        for (Group g : groups()) {
            for (SettingItem item : g.items) {
                if (item.readCommand.startsWith("setting get")) {
                    String[] p = item.readCommand.split(" ");
                    if (AndroidSettings.find(p[2], p[3]) == null) return false;
                }
            }
        }
        return true;
    }
}
