package io.github.bubbagum88.questshell.core;

/**
 * How Guardian's state words are made and how the shell reacts to them,
 * rewritten from the v50 read (libguardian.so and VrShell libshell.so;
 * docs/GUARDIAN-REWRITE.md: slice s3 rows 67, 81; slice s6 part01 rows 30,
 * 46; part02 rows 43, 46). Pure logic ({@code GuardianSystemTest}).
 */
public final class GuardianSystem {
    private GuardianSystem() {}

    /** Setup modes (read: 0 roomscale, 1 stationary, 2 forced, 3 floor only, 4 adjust). */
    public static final int MODE_ROOMSCALE = 0, MODE_STATIONARY = 1, MODE_FORCED = 2,
            MODE_FLOOR_ONLY = 3, MODE_ADJUST = 4;

    /** What the boundary engine knows this frame. */
    public static final class Inputs {
        public boolean trackingReady;   // map/tracking ready
        public boolean boundaryValid;   // an active, valid boundary exists
        public boolean roomscale;       // the active boundary is roomscale
        public boolean needsVerify;     // a remembered boundary awaits confirm
        public boolean outside;         // a device is past the trigger line (engine flag 0x20)
        public boolean farOutside;      // far outside (engine flag 0x80, d < -6 m)
        public int setupMode = MODE_ROOMSCALE;
        public int displayMode;         // tracking display: 0 none, 2 black, 3 black + loading dots
        public boolean trackingLost;
        public boolean visible;
    }

    /** Word 1 from the inputs (read: s3 row 81). */
    public static int word1(Inputs in) {
        boolean t = in.trackingReady, v = in.boundaryValid;
        int w = 0;
        if (t && !v) {
            w |= GuardianState.SETUP_ACTIVE;
            switch (in.setupMode) {
                case MODE_ROOMSCALE: w |= GuardianState.SETUP_ROOMSCALE_START; break;
                case MODE_STATIONARY: w |= GuardianState.SETUP_STATIONARY_START; break;
                case MODE_FLOOR_ONLY: w |= GuardianState.SETUP_FLOOR_ONLY; break;
                case MODE_ADJUST: w |= GuardianState.SETUP_ADJUST_START; break;
                default: break;   // forced (2): no start bit, falls to the default first step
            }
        }
        if (t && v) w |= GuardianState.GUARDIAN_VALID;
        if (t && v && in.needsVerify && !in.farOutside) w |= GuardianState.SETUP_NEEDS_VERIFY;
        if (in.outside && !in.farOutside) w |= GuardianState.EXITED_BOUNDS;
        if (in.outside && in.farOutside) w |= GuardianState.EXITED_BOUNDS_IN_BLACK;
        if (t && in.roomscale) w |= GuardianState.ROOM_SCALE_ACTIVE;
        if (in.trackingLost) w |= GuardianState.TRACKING_LOST;
        if (in.visible) w |= GuardianState.GUARDIAN_VISIBLE;
        return w;
    }

    /** Word 2 from the inputs (read: loading dots at display mode 3, black at any non-zero). */
    public static int word2(Inputs in) {
        int w = 0;
        if (in.displayMode == 3) w |= GuardianState.W2_LOADING_DOTS;
        if (in.displayMode != 0) w |= GuardianState.W2_SHOULD_PUSH_BLACK;
        return w;
    }

    /** The first setup step's name for the state word (read: s3 row 67). */
    public static String firstStep(int word1) {
        if ((word1 & GuardianState.SETUP_ACTIVE) == 0) return null;
        if ((word1 & GuardianState.SETUP_ROOMSCALE_START) != 0) return "roomscaleStart";
        if ((word1 & GuardianState.SETUP_ADJUST_START) != 0) return "setupAdjust";
        if ((word1 & GuardianState.SETUP_FLOOR_ONLY) != 0) return "floorOnlyStart";
        if ((word1 & GuardianState.SETUP_STATIONARY_START) != 0) return "stationaryStart";
        return "defaultSetupStart";
    }

    /**
     * The wake broadcast to the shell: sent when a wake bit is on, at most
     * once every {@link #MIN_GAP_MS}; when no wake bit is on the timer
     * resets, so the next need fires at once (read: s3 row 81).
     */
    public static final class Waker {
        public static final long MIN_GAP_MS = 10_000;
        private long last = Long.MIN_VALUE;

        /** True when a wake should be sent now. */
        public boolean shouldWake(int word1, int word2, long nowMs) {
            boolean need = (word1 & GuardianState.WAKE_MASK) != 0 || (word2 & GuardianState.WAKE_MASK_W2) != 0;
            if (!need) { last = Long.MIN_VALUE; return false; }
            if (last != Long.MIN_VALUE && nowMs - last < MIN_GAP_MS) return false;
            last = nowMs;
            return true;
        }
    }

    /** The shell's Guardian state (read: 0..4 in this order). */
    public enum ShellState { DORMANT, PTOD_ACTIVE, SETUP_ACTIVE, RESOLVING_DIALOGS, INITIALIZING_DIALOGS }

    /** The shell's per-frame Guardian state rule, with its 15-frame hold-off (read). */
    public static final class Shell {
        public static final int HOLD_OFF_FRAMES = 15;
        /** "Active" bits for the shell (read: 0x4041c5 and 0x8004). */
        static final int ACTIVE_W1 = 0x4041c5, ACTIVE_W2 = 0x8004;
        private int holdOff;

        /**
         * One frame. connected: Guardian is on, connected and the home is
         * ready. dialogUp: the Guardian dialog is showing.
         */
        public ShellState frame(boolean connected, int word1, int word2, boolean dialogUp) {
            boolean active = connected && ((word1 & ACTIVE_W1) != 0 || (word2 & ACTIVE_W2) != 0);
            boolean setup = (word1 & GuardianState.SETUP_ACTIVE) != 0;
            if (active && setup && !dialogUp) holdOff = HOLD_OFF_FRAMES; else if (holdOff > 0) holdOff--;
            if (!connected) return dialogUp ? ShellState.RESOLVING_DIALOGS : ShellState.DORMANT;
            if ((word1 & GuardianState.PT_ONDEMAND) != 0) return ShellState.PTOD_ACTIVE;
            if (active) {
                if (dialogUp) return ShellState.SETUP_ACTIVE;
                return holdOff > 0 ? ShellState.SETUP_ACTIVE : ShellState.INITIALIZING_DIALOGS;
            }
            return dialogUp ? ShellState.RESOLVING_DIALOGS : ShellState.DORMANT;
        }

        /** The overlay's setup flow asks to show at SETUP_ACTIVE and later states (read). */
        public static boolean overlayWants(ShellState s, boolean foregroundIsShell) {
            return s.ordinal() >= ShellState.SETUP_ACTIVE.ordinal() && !foregroundIsShell;
        }
    }
}
