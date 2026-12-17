package io.github.bubbagum88.questshell.core;

/**
 * The per-app window list's numbers and tap rule (stock's app menu, quest1-DECOMP rewrite
 * checklist, PR 101). Pure, so it is tested without a headset.
 */
public final class AppWindowRules {
    private AppWindowRules() {}

    /** Panel width in dp (stock's), the row height and the padding above and below the rows. */
    public static final int WIDTH_DP = 216, ROW_DP = 48, PAD_DP = 8;

    /** The panel's height in dp for this many rows: its height wraps them. */
    public static int heightDp(int rows) {
        return 2 * PAD_DP + Math.max(rows, 0) * ROW_DP;
    }

    /** What a tap on a window's row does: {@code true} puts a shown window away, {@code false} restores a hidden one. */
    public static boolean tapMinimises(boolean minimized) {
        return !minimized;
    }
}
