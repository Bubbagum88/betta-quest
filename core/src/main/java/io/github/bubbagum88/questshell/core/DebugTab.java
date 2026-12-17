package io.github.bubbagum88.questshell.core;

/**
 * When the bar's debug tab is out (quest1-DECOMP spec 60 section 6).
 *
 * <p>Stock shows the tab only for Meta's employee flag; Betta shows it when
 * its own developer switch is on ({@code enabled}). The tab opens when the
 * pointer enters the profile button, stays while the pointer is on it, and
 * goes away {@link #DISMISS_MS} after the pointer leaves it, unless it is
 * pinned. The view calls {@link #frame(long)} once per frame with the time
 * since the last frame and slides the tab out when {@link #shouldDismiss()}
 * turns true, then calls {@link #dismissed()}. Pure, so it is tested.
 */
public final class DebugTab {
    /** Time to live after the pointer leaves the tab. */
    public static final long DISMISS_MS = 1000;
    /** Time to live in automation mode, as stock. */
    public static final long DISMISS_MS_AUTOMATION = 5000;
    /** How often the readout is redone. */
    public static final long READOUT_MS = 2013;
    /** Slide in and out. */
    public static final long SLIDE_MS = 150;

    private final long dismissMs;
    private boolean enabled;
    private boolean pinned;
    private boolean shown;
    private boolean hovered;
    private long timeToLive;
    private long sinceReadout = Long.MAX_VALUE / 2;

    public DebugTab(boolean automation) {
        this.dismissMs = automation ? DISMISS_MS_AUTOMATION : DISMISS_MS;
        this.timeToLive = dismissMs;
    }

    /** Betta's developer switch. Turning it off takes the tab away at once. */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        if (!enabled) { shown = false; hovered = false; }
        else if (pinned) open();
    }

    /** The "pin debug tab" switch: a pinned tab stays out. Unpinning starts the normal countdown. */
    public void setPinned(boolean pinned) {
        this.pinned = pinned;
        if (pinned && enabled) open();
        else timeToLive = dismissMs;
    }

    /** The pointer entered the profile button: open the tab if it is allowed. */
    public void profileHovered() {
        if (enabled) open();
    }

    /** The pointer entered (true) or left (false) the tab itself. Leaving restarts the countdown. */
    public void tabHovered(boolean on) {
        hovered = on;
        if (!on) timeToLive = dismissMs;
    }

    /** Once per frame. Returns true when the readout is due. */
    public boolean frame(long elapsedMs) {
        if (!shown || elapsedMs < 0) return false;
        if (!hovered) timeToLive -= elapsedMs;
        sinceReadout += elapsedMs;
        if (sinceReadout > READOUT_MS) {
            sinceReadout = 0;
            return true;
        }
        return false;
    }

    /** True when the tab should slide back behind the bar. */
    public boolean shouldDismiss() {
        return shown && !pinned && !hovered && timeToLive <= 0;
    }

    /** The view finished sliding the tab away. */
    public void dismissed() {
        shown = false;
    }

    public boolean isShown() { return shown; }

    public boolean isPinned() { return pinned; }

    private void open() {
        if (!shown) sinceReadout = Long.MAX_VALUE / 2;   // first frame refreshes the readout
        shown = true;
        timeToLive = dismissMs;
    }
}
