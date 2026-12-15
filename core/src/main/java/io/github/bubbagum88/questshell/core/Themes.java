package io.github.bubbagum88.questshell.core;

import android.content.Context;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** The themes Betta ships, and the one the user picked (a separate setting from the layout). */
public final class Themes {
    public static final String DEFAULT_ID = "daylight";
    private static final String PREFS = "theme";
    private static final String KEY = "theme_id";

    /** Betta's original look so far (the light panel colours in colors.xml). */
    public static final Theme DAYLIGHT = Theme.builder("daylight", "Daylight").build();

    /** Deep slate with a warm amber accent and teal secondary. */
    public static final Theme HARBOR = Theme.builder("harbor", "Harbor")
            .colors(0xFF181E2A, 0xFF242C3C, 0xFF303A4E, 0xFF1E2534)
            .text(0xFFECF0F6, 0xFF96A2B8)
            .accent(0xFFF2AA42, 0xFF181E2A)
            .danger(0xFFEC6E78)
            .dock(0xE61E2534, 0x1FFFFFFF)
            .tile(0xFF303A4E)
            .focus(0xFF5EC8B8)
            .shape(28, 22)
            .build();

    /** Harbor's colours with squarer corners: the Quest 1 flavour of Classic. */
    public static final Theme HARBOR_SQUARE = Theme.builder("harbor-square", "Harbor Square")
            .colors(0xFF181E2A, 0xFF242C3C, 0xFF303A4E, 0xFF1E2534)
            .text(0xFFECF0F6, 0xFF96A2B8)
            .accent(0xFFF2AA42, 0xFF181E2A)
            .danger(0xFFEC6E78)
            .dock(0xE61E2534, 0x1FFFFFFF)
            .tile(0xFF303A4E)
            .focus(0xFF5EC8B8)
            .shape(8, 6)
            .build();

    private static final List<Theme> ALL = Collections.unmodifiableList(
            Arrays.asList(DAYLIGHT, HARBOR, HARBOR_SQUARE));

    private Themes() {}

    public static List<Theme> all() { return ALL; }

    /** The theme with this id, or the default when the id is null or unknown. */
    public static Theme byId(String id) {
        for (Theme t : ALL) if (t.id.equals(id)) return t;
        return DAYLIGHT;
    }

    public static Theme current(Context context) {
        return byId(Storage.prefs(context, PREFS).getString(KEY, DEFAULT_ID));
    }

    public static void set(Context context, Theme theme) {
        Storage.prefs(context, PREFS).edit().putString(KEY, theme.id).apply();
    }
}
