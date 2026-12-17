package io.github.bubbagum88.questshell.core;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Guardian's setup dialogs and the action word each button sends,
 * rewritten from the line-by-line read of Guardian.apk's Java (v50, code
 * 455911167; quest1-DECOMP research/meta-os/guardian-rewrite/
 * checklist-s8-java.md rows 80-121) and libguardian.so (s3 part00 row 62).
 * Only the dialogs Quest 1 uses. Dialog ids are {@code GUARDIAN_<NAME>};
 * the text is Betta's own (stock's is not copied). Pure logic.
 */
public final class GuardianDialogs {
    private GuardianDialogs() {}

    public static final String PREFIX = "GUARDIAN_";

    /** Action words the setup flow accepts (read); any other result is ignored. */
    public static final Set<String> SETUP_ACTIONS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "startSetup", "resetFloorHeight", "setFloorHeight", "stationaryToRoomScale", "selectStationary",
            "startBoundaryMode", "stationaryComplete", "completeDrawing", "setupComplete", "cancel")));

    /** Buttons per dialog, primary first (read). */
    private static final Map<String, List<String>> BUTTONS = new HashMap<>();
    /** The dialog's back action, when it has one (read). */
    private static final Map<String, String> BACK = new HashMap<>();

    private static void d(String name, String back, String... actions) {
        BUTTONS.put(name, Collections.unmodifiableList(Arrays.asList(actions)));
        if (back != null) BACK.put(name, back);
    }

    static {
        d("WELCOME", null, "startSetup");
        d("MAP_SETUP", null, "startSetup");
        d("MAP_RELOC", null);
        d("MAP_FOUND", null, "confirm", "forceSetup");
        d("CONFIRM_FLOOR", null, "setFloorHeight", "resetFloorHeight", "cancel");
        d("DRAW_BOUNDARY", "startSetup", "selectStationary");
        d("BOUNDARY_MAX_POINTS_REACHED", null, "startBoundaryMode");
        d("BOUNDARY_SETUP_FAILED", null, "selectStationary", "startBoundaryMode");
        d("SIZE_NOT_OPTIMAL", null, "completeDrawing", "startBoundaryMode");
        d("BOUNDARY_CONFIRM", "startBoundaryMode", "completeDrawing", "startBoundaryMode");
        d("BOUNDARY_COMPLETE", "startBoundaryMode", "setupComplete");
        d("BOUNDARY_COMPLETE_NOT_OPTIMAL", "startBoundaryMode", "setupComplete");
        d("STATIONARY_COMPLETE", null, "stationaryComplete", "cancel", "stationaryToRoomScale");
        d("LEFT_BOUNDS", null, "forceSetup", "switchToStationary");
        d("LEFT_BOUNDS_IN_BLACK", null, "forceSetup", "switchToStationary");
        d("LEFT_BOUNDS_STATIONARY", null, "switchToRoomscale", "switchToStationary");
        d("TRACKING_LOST", null);
        d("TOO_BRIGHT", null);
        d("TOO_DARK", null);
        d("BAD_TEXTURE", null);
        d("PT_WARNING", null, "acknowledgePtWarning");
        d("PT_WARNING_SETUP", null, "acknowledgePtWarning");
        d("GUARDIAN_NOT_SAVED", null, "restartHeadset", "spsErrorConfirm");
    }

    /** The dialog id stock uses for a name (read: GUARDIAN_ + name). */
    public static String dialogId(String name) { return PREFIX + name; }

    /** Buttons' action words, primary first; empty for a dialog with none; null when unknown. */
    public static List<String> buttons(String name) { return BUTTONS.get(name); }

    public static String back(String name) { return BACK.get(name); }

    /**
     * Whether a button shows (read): {@code cancel} only when setup may be
     * cancelled ({@code canCancelGuardianSetup=true} in the launch data).
     */
    public static boolean shows(String action, boolean canCancel) {
        return !"cancel".equals(action) || canCancel;
    }

    /** {@code stationaryComplete} is enabled only after the body is scrolled to the end (read). */
    public static boolean needsScrollToEnable(String name, String action) {
        return "STATIONARY_COMPLETE".equals(name) && "stationaryComplete".equals(action);
    }

    /**
     * The dialog for the drawn outline's size (read: recommended 2 m x 2 m,
     * minimum 1 m x 1 m as stock's text says; stock's own thresholds are not
     * printed, so these are the stated sizes): too small = BOUNDARY_SETUP_FAILED,
     * under the recommendation = SIZE_NOT_OPTIMAL, else BOUNDARY_CONFIRM.
     */
    public static String afterDrawing(float boxWidthM, float boxDepthM) {
        float lo = Math.min(boxWidthM, boxDepthM), hi = Math.max(boxWidthM, boxDepthM);
        if (lo < MIN_SIDE_M) return "BOUNDARY_SETUP_FAILED";
        if (lo < RECOMMENDED_SIDE_M || hi < RECOMMENDED_SIDE_M) return "SIZE_NOT_OPTIMAL";
        return "BOUNDARY_CONFIRM";
    }

    public static final float MIN_SIDE_M = 1.0f, RECOMMENDED_SIDE_M = 2.0f;
}
