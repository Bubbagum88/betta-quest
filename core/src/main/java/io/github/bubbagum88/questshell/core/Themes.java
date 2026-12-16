package io.github.bubbagum88.questshell.core;

import android.content.Context;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** The themes Betta ships, and the one the user picked (a separate setting from the layout). */
public final class Themes {
    public static final String DEFAULT_ID = "stock-dark";
    private static final String PREFS = "theme";
    private static final String KEY = "theme_id";

    /**
     * Betta's stock look from main: the light panel colours in colors.xml (panel F1F5F9, text 0F172A,
     * blue 2563EB accent, E2E8F0 tiles, translucent light dock), with the Theme defaults for shape and
     * type. The id stays "daylight" so saved choices and the default keep working; only the name shown
     * in Settings changed.
     */
    public static final Theme DAYLIGHT = Theme.builder("daylight", "Betta Classic").build();

    /**
     * The v50 shell's own colour roles (docs/STYLE-VALUES.md "Colour", read from the decomp): panel
     * gray 80, cards gray 70, menus gray 60, side panel gray 90, primary text gray 10, secondary
     * white 60 %, primary/selected blue 70, selected outline blue 50, danger red 70, scrim black
     * 60 %; panel corner 20 dp, tile corner 8 dp. Betta's default on Lineage (isaac 12-16: match
     * the decomp first). Colours only: the art stays Betta's own.
     */
    public static final Theme STOCK_DARK = Theme.builder("stock-dark", "Betta Dark")
            .colors(0xFF2D2D2D, 0xFF3B3B3B, 0xFF515151, 0xFF232323)
            .text(0xFFF0F0F0, 0x99FFFFFF)
            .accent(0xFF024ABE, 0xFFFFFFFF)
            .danger(0xFFB01717)
            .dock(0xFF2D2D2D, 0x19FFFFFF)
            .tile(0xFF3B3B3B)
            .focus(0xFF317CF2)
            .shape(20, 8)
            .build();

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

    /** A lighter slate with the rounder, softer corners of the Quest 2 panels. */
    public static final Theme HARBOR_SOFT = Theme.builder("harbor-soft", "Harbor Soft")
            .colors(0xFF2A3346, 0xFF37425A, 0xFF46526C, 0xFF313B52)
            .text(0xFFF2F5FA, 0xFFC2CBDB)
            .accent(0xFFF2AA42, 0xFF1B2230)
            .danger(0xFFF08088)
            .dock(0xE6313B52, 0x26FFFFFF)
            .tile(0xFF46526C)
            .focus(0xFF5EC8B8)
            .shape(40, 30)
            .build();

    private static final List<Theme> ALL = Collections.unmodifiableList(
            Arrays.asList(STOCK_DARK, DAYLIGHT, HARBOR, HARBOR_SQUARE, HARBOR_SOFT));

    private Themes() {}

    public static List<Theme> all() { return ALL; }

    /** The theme with this id, or the default when the id is null or unknown. */
    public static Theme byId(String id) {
        for (Theme t : ALL) if (t.id.equals(id)) return t;
        return STOCK_DARK;
    }

    public static Theme current(Context context) {
        return byId(Storage.prefs(context, PREFS).getString(KEY, DEFAULT_ID));
    }

    public static void set(Context context, Theme theme) {
        Storage.prefs(context, PREFS).edit().putString(KEY, theme.id).apply();
    }
}
