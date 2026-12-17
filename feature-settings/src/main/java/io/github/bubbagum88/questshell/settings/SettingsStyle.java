package io.github.bubbagum88.questshell.settings;

/**
 * The sizes of Settings' frame, in dp, in one place so a theme can change
 * colours without touching layout. Numbers are the v50 panel's newer set,
 * read from the decompiled shell's layout and dimension tables: quest1-DECOMP
 * spec 59 sections 3 (newer sizes) and 5 (the Settings frame). Names are
 * Betta's own. Colours come from the current {@code Theme}.
 */
final class SettingsStyle {
    private SettingsStyle() {}

    /** The panel layer Settings asks for (spec 59 section 4). */
    static final int PANEL_WIDTH = 800;
    static final int PANEL_HEIGHT = 500;

    /** First page: four columns of category tiles (spec 59 section 5, Grid). */
    static final int GRID_COLUMNS = 4;
    static final int TILE_WIDTH = 176;
    static final int TILE_HEIGHT = 100;
    static final int TILE_GAP = 16;
    static final int GRID_MARGIN = 16;
    static final int SEARCH_WIDTH = 368;
    static final int SEARCH_HEIGHT = 40;
    /** Search results sit this far below the bar, with this much space under the last one. */
    static final int RESULTS_TOP = 26;
    static final int RESULTS_BOTTOM = 64;

    /** Side nav (section 5 Frame, section 3 sizes). */
    static final int NAV_WIDTH = 256;
    static final int NAV_LEFT = 16;
    static final int NAV_PADDING = 8;
    static final int NAV_ITEM_GAP = 4;
    static final int NAV_ITEM_MIN_HEIGHT = 40;
    static final int NAV_ITEM_INSET = 8;
    static final int NAV_ITEM_PADDING_V = 22;
    /** A one-line nav item is a pill. */
    static final int NAV_ITEM_CORNER = 20;

    /** Toolbar over the content: back button and title. */
    static final int TOOLBAR_TOP = 16;
    static final int TOOLBAR_HEIGHT = 40;
    static final int BACK_SIZE = 40;
    static final int BACK_GAP = 16;
    /** The content list starts this far from the top. */
    static final int CONTENT_TOP = 64;
    static final int CONTENT_SIDE = 16;

    /** Rows (section 5 Rows). */
    static final int ROW_MIN_HEIGHT = 72;
    static final int ROW_PADDING_H = 16;
    static final int ROW_PADDING_V = 12;
    static final int ROW_MARGIN = 8;
    static final int ROW_ACTION_GAP = 12;

    /** Corners (section 3, newer set). */
    static final int CARD_CORNER = 16;
    /** Info box corner and side margin (spec 59). */
    static final int INFO_CORNER = 12;
    /** Round badge behind a category glyph on a grid tile (Betta's own). */
    static final int TILE_GLYPH_SIZE = 32;
    static final int INFO_SIDE_MARGIN = 24;
    static final int FIELD_CORNER = 20;

    /** Type sizes, sp (spec 59 section 2): Body 1 and Body 2. */
    static final int BODY1 = 14;
    static final int BODY2 = 11;

    /** Fills the newer dark set gives by role (spec 59 section 2). */
    static final int FILL_WHITE_10 = 0x19FFFFFF;
    static final int FILL_HOVER = 0x33FFFFFF;
    static final int DIVIDER = 0x26FFFFFF;
}
