package io.github.bubbagum88.questshell.core;

/**
 * What a press on the universal bar does (quest1-DECOMP spec 60 sections 3
 * and 5). Pure, so it is tested; the bar view turns the answer into a
 * {@code systemAction} or a navigation.
 */
public final class BarActions {
    private BarActions() {}

    /** Hold this long without moving before a tile press becomes a drag (stock default). */
    public static final long DRAG_HOLD_MS = 300;
    /** Shortest and longest hold stock accepts from its flag. */
    public static final long DRAG_HOLD_MIN_MS = 175, DRAG_HOLD_MAX_MS = 300;
    /** The drop area is this much wider than the bar, in dp. */
    public static final int DROP_EXTRA_WIDTH_DP = 140;
    /** The drop area's height, in dp. */
    public static final int DROP_HEIGHT_DP = 286;
    /** The drop area's centre sits this far above the bar's centre, in dp (IA layout). */
    public static final int DROP_OFFSET_DP = 218;
    /** A drop unpins only in the part of the drop area away from the bar: v below this. */
    public static final float DROP_MAX_V = 0.8f;
    /** An app with at least this many panels opens the app menu instead of launching. */
    public static final int APP_MENU_MIN_PANELS = 2;

    public enum Press {
        /** Bring the panels forward ({@code systemAction foregroundPanels}). */
        FOREGROUND,
        /** Send them back ({@code systemAction backgroundPanels}): the button acts as a close. */
        BACKGROUND,
        /** Nothing is open: navigate to the button's route. */
        OPEN
    }

    /**
     * A status button (notifications, quick settings, profile) toggles its
     * panel: backgrounded panels come forward, panels in front go back,
     * otherwise its route opens.
     */
    public static Press statusButton(boolean hasBackgrounded, boolean hasForegrounded) {
        if (hasBackgrounded) return Press.FOREGROUND;
        if (hasForegrounded) return Press.BACKGROUND;
        return Press.OPEN;
    }

    /** A held tile becomes a drag only if it stayed where it was pressed. */
    public static boolean dragStarts(long heldMs, long holdMs, boolean tileMoved, boolean directTouch) {
        return !directTouch && !tileMoved && heldMs >= clampHold(holdMs);
    }

    /** The hold time from a setting, kept in stock's accepted range; out of range means the default. */
    public static long clampHold(long holdMs) {
        return holdMs < DRAG_HOLD_MIN_MS || holdMs > DRAG_HOLD_MAX_MS ? DRAG_HOLD_MS : holdMs;
    }

    /**
     * Whether a dragged tile dropped at (u, v) on the drop area unpins the
     * app. v runs 0 at the top (away from the bar) to 1 at the bottom.
     */
    public static boolean dropUnpins(boolean onDropArea, float v, boolean removable) {
        return removable && onDropArea && v < DROP_MAX_V;
    }

    /** Whether a tile press opens the app menu rather than launching (two or more panels). */
    public static boolean opensAppMenu(int panelCount) {
        return panelCount >= APP_MENU_MIN_PANELS;
    }
}
