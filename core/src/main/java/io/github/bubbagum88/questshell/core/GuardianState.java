package io.github.bubbagum88.questshell.core;

/**
 * Guardian's 32-bit system state word (spec 45, section 2), as a pure model.
 *
 * <p>Bit values and names are Guardian's own table (spec 45; the full table
 * was read from v50 libguardian.so, docs/GUARDIAN-REWRITE.md, slice s3
 * rows 5, 79, 81). How Betta obtains the word (Meta's
 * GuardianSDK IPC, whose wire format was not read) is not part of this class.
 */
public final class GuardianState {
    public static final int SETUP_ACTIVE = 0x1;
    public static final int EXITED_BOUNDS = 0x4;
    public static final int ROOM_SCALE_ACTIVE = 0x8;
    public static final int EXITED_BOUNDS_IN_BLACK = 0x40;
    public static final int PT_WARNING = 0x80;
    public static final int SETUP_NEEDS_VERIFY = 0x100;
    public static final int PT_ONDEMAND = 0x8000;
    public static final int GUARDIAN_VISIBLE = 0x2000;
    public static final int GUARDIAN_VALID = 0x80000;
    public static final int SURFACE_SETUP_ACTIVE = 0x400000;
    public static final int SETUP_ROOMSCALE_START = 0x10;
    public static final int SETUP_STATIONARY_START = 0x20;
    public static final int SETUP_FLOOR_ONLY = 0x400;
    public static final int TRACKING_LOST = 0x4000;
    public static final int SETUP_ADJUST_START = 0x20000;
    public static final int SYSTEM_PT_VISIBLE = 0x40000;
    public static final int PLAYSPACE_SCAN_WARNING = 0x100000;
    public static final int SHOULD_USE_GUARDIAN_RAY = 0x200000;

    /** The second state word (read). */
    public static final int W2_DIRECTIONAL_PT = 0x1;
    public static final int W2_SHOW_SWITCH_SPACE_DIALOG = 0x4;
    public static final int W2_LOADING_DOTS = 0x10;
    public static final int W2_SHOULD_PUSH_BLACK = 0x20;

    /** Guardian wakes the shell when any of these is on (read: 0x4081c5). */
    public static final int WAKE_MASK = 0x4081c5;
    /** ... or any of these in the second word (read: 0x18004). */
    public static final int WAKE_MASK_W2 = 0x18004;

    /** Spec 45 section 3: while any of these is on, the user must act. */
    private static final int USER_MUST_ACT = SETUP_ACTIVE | EXITED_BOUNDS
            | EXITED_BOUNDS_IN_BLACK | PT_WARNING | SETUP_NEEDS_VERIFY
            | PT_ONDEMAND | SURFACE_SETUP_ACTIVE;

    private final int bits;

    public GuardianState(int bits) { this.bits = bits; }

    public int bits() { return bits; }

    public boolean has(int bit) { return (bits & bit) != 0; }

    /** True when Guardian wants the shell to show something. */
    public boolean userMustAct() { return (bits & USER_MUST_ACT) != 0; }

    /** A boundary exists but the user has not confirmed it (spec 45). */
    public boolean needsConfirm() { return has(SETUP_NEEDS_VERIFY); }

    /** Spec 45: SETUP_NEEDS_VERIFY counts as setup being active. */
    public boolean setupActive() { return has(SETUP_ACTIVE) || has(SETUP_NEEDS_VERIFY); }
}
