package io.github.bubbagum88.questshell.core;

/**
 * What the headset shows when it is put on, loses tracking or
 * relocalises, rewritten from the line-by-line read of v50 libguardian.so
 * (quest1-DECOMP research/meta-os/guardian-rewrite/: s3 part00 rows 12-34,
 * s4 part00 rows 53-57, s4 part02 rows 88-95). Behaviour only, our code.
 * Stock has a passthrough variant and a black variant; Lineage has no
 * passthrough, so this is the black one. Pure logic.
 */
public final class GuardianTracking {
    public enum State { UNMOUNTED, SETTLING, TRACKING, TRACKING_LOST, PROLONGED_LOSS, RELOCALIZING, OS_DIALOG }

    /** Display: 0 nothing, 2 black, 3 black with loading dots (read). */
    public static final int SHOW_NOTHING = 0, SHOW_BLACK = 2, SHOW_BLACK_DOTS = 3;

    /** Read: settle 1.5 s after mount or a dialog closing. */
    public static final long SETTLE_MS = 1500;
    /** Read: 1.5 s more of loss before the prolonged-loss screen. */
    public static final long PROLONGED_MS = 1500;

    private State state = State.UNMOUNTED;
    private long since;

    public State state() { return state; }

    /**
     * One update. mounted: proximity says on the head (a missing sensor
     * counts as unmounted, read). tracked: position tracked.
     * relocalizing: the tracker is relocalising. osDialog: a system dialog
     * is up (it wins over everything, read).
     */
    public State update(boolean mounted, boolean tracked, boolean relocalizing, boolean osDialog, long nowMs) {
        State next = state;
        if (!mounted) next = State.UNMOUNTED;
        else if (osDialog) next = State.OS_DIALOG;
        else switch (state) {
            case UNMOUNTED:
            case OS_DIALOG:
                next = State.SETTLING;
                break;
            case SETTLING:
                if (nowMs - since >= SETTLE_MS) next = pick(tracked, relocalizing);
                break;
            case TRACKING:
                if (!tracked || relocalizing) next = pick(tracked, relocalizing);
                break;
            case TRACKING_LOST:
                if (tracked && !relocalizing) next = State.TRACKING;
                else if (relocalizing) next = State.RELOCALIZING;
                else if (nowMs - since >= PROLONGED_MS) next = State.PROLONGED_LOSS;
                break;
            case PROLONGED_LOSS:
                if (tracked && !relocalizing) next = State.TRACKING;   // read: exits only when tracking returns
                break;
            case RELOCALIZING:
                if (!relocalizing) next = tracked ? State.TRACKING : State.TRACKING_LOST;
                break;
        }
        if (next != state) { state = next; since = nowMs; }
        return state;
    }

    private static State pick(boolean tracked, boolean relocalizing) {
        if (relocalizing) return State.RELOCALIZING;
        return tracked ? State.TRACKING : State.TRACKING_LOST;
    }

    /** What to show (read, black variant). */
    public int display() {
        switch (state) {
            case UNMOUNTED: case SETTLING: case TRACKING_LOST: case PROLONGED_LOSS: return SHOW_BLACK;
            case RELOCALIZING: return SHOW_BLACK_DOTS;
            default: return SHOW_NOTHING;   // TRACKING; OS_DIALOG stops pushing black (read)
        }
    }

    /** The tracking-lost dialog shows over black only in prolonged loss (read). */
    public boolean showLossDialog() { return state == State.PROLONGED_LOSS; }

    /** Tracking-quality reason by priority (read: dark > bright > no texture > generic). */
    public static int lossDialogId(int environmentBits) {
        if ((environmentBits & 0x2) != 0) return 19;   // TOO_DARK
        if ((environmentBits & 0x4) != 0) return 18;   // TOO_BRIGHT
        if ((environmentBits & 0x8) != 0) return 20;   // BAD_TEXTURE
        return 17;                                      // TRACKING_LOST
    }
}
