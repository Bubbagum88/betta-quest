package io.github.bubbagum88.questshell.core;

/**
 * What a {@code systemux://guardian/<word>} route asks Guardian to do.
 *
 * <p>Source: the full read of VrShell libshell.so 455911078 (firmware v50
 * {@code user-49845030443200410}; quest1-DECOMP
 * {@code research/meta-os/guardian-rewrite/} slice s7 row 99, s6 row 4) and
 * spec 45 section 4. The words are interop and kept as they are. Which setup
 * mode a word starts is read for roomscale, stationary and adjust; the
 * floor-only and plain {@code setup} mappings are inferred and marked.
 *
 * <p>{@link #lineageNow()} says whether Betta on LineageOS can act on it
 * today: Monado keeps only a floor and one boundary ({@link Playspace}), so
 * stationary mode, surfaces, room capture and passthrough are not there.
 * Pure logic, unit-tested ({@code GuardianRequestTest}).
 */
public final class GuardianRequest {

    /** A Guardian route word and what it starts. */
    public enum Action {
        /** {@code setup}: start setup with the default mode (roomscale, inferred). */
        SETUP("setup", 0, true, true),
        /** {@code roomscale-setup}: roomscale setup, mode 0 (read). */
        ROOMSCALE_SETUP("roomscale-setup", 0, true, true),
        /** {@code switch-roomscale}: from stationary to roomscale, mode 0. */
        SWITCH_ROOMSCALE("switch-roomscale", 0, true, true),
        /** {@code stationary-setup}: stationary setup, mode 1 (read). */
        STATIONARY_SETUP("stationary-setup", 1, true, false),
        /** {@code adjust-setup}: adjust the existing boundary, mode 4 (read). */
        ADJUST_SETUP("adjust-setup", 4, true, false),
        /** {@code guardian-adjust-floor}: set the floor again only, mode 3 (inferred). */
        ADJUST_FLOOR("guardian-adjust-floor", 3, true, true),
        /** {@code guardian-clear-history}: forget saved boundaries. */
        CLEAR_HISTORY("guardian-clear-history", -1, true, true),
        /** {@code passthrough-on-demand}: show passthrough now. */
        PASSTHROUGH_ON_DEMAND("passthrough-on-demand", -1, true, false),
        /** {@code update_state}: the wake extra Guardian sends; refresh state, start nothing. */
        UPDATE_STATE("update_state", -1, true, true),
        /** Scene words: Quest 2 and later only (no surfaces or room capture on Quest 1). */
        CLEAR_SURFACES("guardian-clear-surfaces", -1, false, false),
        CREATE_DESK("guardian-create-desk", -1, false, false),
        CREATE_SURFACE("guardian-create-surface", -1, false, false),
        ROOM_CAPTURE("room-capture", -1, false, false),
        DRAW_COUCH("drawCouch", -1, false, false),
        /** A word not in the read list. */
        UNKNOWN("", -1, false, false);

        /** The route word as VrShell matches it (case kept: {@code drawCouch}). */
        public final String word;
        /** Setup mode it starts (0 roomscale, 1 stationary, 3 floor-only, 4 adjust), or -1. */
        public final int setupMode;
        /** Stock does it on a Quest 1. */
        public final boolean onQuest1;
        private final boolean lineage;

        Action(String word, int setupMode, boolean onQuest1, boolean lineage) {
            this.word = word;
            this.setupMode = setupMode;
            this.onQuest1 = onQuest1;
            this.lineage = lineage;
        }
    }

    private GuardianRequest() {}

    /** The action for a route; {@link Action#UNKNOWN} unless it is a Guardian route with a known word. */
    public static Action of(Route route) {
        if (route == null || route.kind() != Route.Kind.GUARDIAN) return Action.UNKNOWN;
        String word = route.path();
        int slash = word.indexOf('/');
        if (slash >= 0) word = word.substring(0, slash);
        if (word.isEmpty()) return Action.SETUP;   // bare systemux://guardian (inferred: same as setup)
        for (Action a : Action.values()) {
            if (a != Action.UNKNOWN && a.word.equals(word)) return a;
        }
        return Action.UNKNOWN;
    }

    /** Whether Betta on LineageOS can carry this out today (see class note). */
    public static boolean lineageNow(Action a) { return a.lineage; }

    /** Whether it starts a setup flow (shows the play-area panel). */
    public static boolean startsSetup(Action a) { return a.setupMode >= 0; }

    /**
     * The Playspace command line a non-setup action sends on LineageOS, or
     * null: clear-history drops Monado's boundary (it keeps one per boot, so
     * "history" is just that one).
     */
    public static String playspaceLine(Action a) {
        return a == Action.CLEAR_HISTORY ? Playspace.boundaryClear() : null;
    }

    /**
     * Whether the overlay should ask to take over for Guardian (s6 row 4,
     * read): the shell's Guardian state (0 DORMANT, 1 PTOD_ACTIVE,
     * 2 SETUP_ACTIVE, 3 RESOLVING_DIALOGS, 4 INITIALIZING_DIALOGS) is 2 or
     * more, and the app in front is not the shell itself.
     */
    public static boolean requestsActivation(int shellState, boolean shellInFront) {
        return !shellInFront && shellState >= 2 && shellState <= 4;
    }
}
