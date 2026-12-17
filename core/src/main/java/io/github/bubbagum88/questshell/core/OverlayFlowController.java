package io.github.bubbagum88.questshell.core;

import java.util.Set;

/**
 * The over-game overlay's flow state machine (spec 42, sections 2 to 3),
 * pure logic, rewritten from the native overlay flow controller of VrShell
 * v50 (libshell: reset, broadcast routing, home button, primary-package
 * change, read in the decomp; see docs/PORT-OVERLAY-NOTIFICATIONS-QS.md):
 *
 * <ul>
 * <li><b>One flow at a time.</b> The controller holds a single current flow;
 *     turning one on ends the one before. (Betta's first version kept a set;
 *     stock keeps one.)</li>
 * <li><b>Routing.</b> A guardian, launch or similar request is offered to the
 *     Guardian flow first, then the keyboard flow; if neither claims it, the
 *     desktop flow takes it, with an "appear" cue when the desktop was not
 *     already up. Dialog requests are not routed here.</li>
 * <li><b>Home button.</b> Unless Guardian is the current flow, a home press
 *     resumes the app underneath: the overlay resets and plays a "dismiss"
 *     cue.</li>
 * <li><b>Primary package.</b> When the app in front changes to a different
 *     non-system app (and the change is not silent), the overlay resets and
 *     remembers it as the primary package. Every reset forgets it first.</li>
 * </ul>
 *
 * Input focus (spec 42's {@code setOverlayInputFocus}) follows the current
 * flow. Drawing over a running app is the compositor's job; this class does
 * not do it.
 */
public final class OverlayFlowController {

    /** Why the overlay reset. Stock numbers these; their names were not read. */
    public enum ResetReason {
        /** The user went back to the app (home button, resume request). Stock 1. */
        RESUME_PRIMARY,
        /** Another app came to the front. Stock 4. */
        PRIMARY_CHANGED,
        /** Another immersive app came to the front. Stock 6. */
        PRIMARY_CHANGED_IMMERSIVE,
        /** Reset that keeps the desktop flow's state. Stock 7. */
        KEEP_DESKTOP,
        /** Any other caller. */
        OTHER
    }

    /** Sound cues the overlay asks for (stock names them "appear" and "disappear"). */
    public enum Cue { APPEAR, DISMISS }

    /** Decides whether a flow claims a request URI (stock: each flow parses it). */
    public interface Claimer {
        boolean claims(String uri);
    }

    public interface Listener {
        void onFlowChanged(OverlayFlow flow, boolean active);
        void onInputFocusChanged(boolean focused);
        default void onReset(ResetReason reason) {}
        default void onCue(Cue cue) {}
    }

    private final Set<String> systemPackages;
    private final Listener listener;
    private OverlayFlow current;
    private boolean focused;
    private String primaryPackage;

    public OverlayFlowController(Set<String> systemPackages, Listener listener) {
        this.systemPackages = systemPackages;
        this.listener = listener;
    }

    /** Make {@code flow} the current flow, ending the one before. False if it already was. */
    public boolean activate(OverlayFlow flow) {
        if (current == flow) return false;
        if (current != null) listener.onFlowChanged(current, false);
        current = flow;
        listener.onFlowChanged(flow, true);
        updateFocus();
        return true;
    }

    /** End {@code flow} if it is current. False if it was not. */
    public boolean deactivate(OverlayFlow flow) {
        if (current != flow || flow == null) return false;
        current = null;
        listener.onFlowChanged(flow, false);
        updateFocus();
        return true;
    }

    public boolean isActive(OverlayFlow flow) { return current == flow; }

    /** The current flow, or null. */
    public OverlayFlow current() { return current; }

    public boolean hasInputFocus() { return focused; }

    /**
     * A guardian, launch or similar request: Guardian, then keyboard, then
     * the desktop flow. Returns the flow that took it.
     */
    public OverlayFlow route(String uri, Claimer guardian, Claimer keyboard) {
        if (guardian != null && guardian.claims(uri)) {
            activate(OverlayFlow.GUARDIAN);
            return OverlayFlow.GUARDIAN;
        }
        if (keyboard != null && keyboard.claims(uri)) {
            activate(OverlayFlow.KEYBOARD);
            return OverlayFlow.KEYBOARD;
        }
        if (current != OverlayFlow.DESKTOP) listener.onCue(Cue.APPEAR);
        activate(OverlayFlow.DESKTOP);
        return OverlayFlow.DESKTOP;
    }

    /**
     * The home button was pressed over the app. Unless Guardian is up, go
     * back to the app. True when the overlay was dismissed. (Stock also
     * checks a state flag of the current frame that was not identified.)
     */
    public boolean onHomeButton() {
        if (current == OverlayFlow.GUARDIAN) return false;
        resumePrimaryClient();
        return true;
    }

    /** Something asked to return to the app underneath (stock defers this to the next frame). */
    public void resumePrimaryClient() {
        reset(ResetReason.RESUME_PRIMARY);
        listener.onCue(Cue.DISMISS);
    }

    /** Ends the current flow and forgets the primary package. */
    public void reset(ResetReason reason) {
        if (current != null) {
            OverlayFlow ended = current;
            current = null;
            listener.onFlowChanged(ended, false);
            updateFocus();
        }
        listener.onReset(reason);
        primaryPackage = null;
    }

    /**
     * The app in front changed. A change to a different non-system app resets
     * the overlay (unless {@code silent}) and becomes the primary package.
     * Returns whether it counted as a change.
     */
    public boolean onPrimaryPackage(String pkg, boolean system, boolean immersive, boolean silent) {
        if (pkg == null || system) return false;
        boolean changed = !pkg.equals(primaryPackage);
        if (changed && !silent) {
            reset(immersive ? ResetReason.PRIMARY_CHANGED_IMMERSIVE : ResetReason.PRIMARY_CHANGED);
            primaryPackage = pkg;
        }
        return changed;
    }

    /** {@link #onPrimaryPackage} with the system list given at construction. */
    public void onForegroundPackage(String pkg) {
        onPrimaryPackage(pkg, pkg == null || systemPackages.contains(pkg), false, false);
    }

    /** The last non-system app seen since the last reset, or null. */
    public String primaryPackage() { return primaryPackage; }

    /**
     * Guardian wants the shell (spec 45): switch the Guardian flow to match.
     * Returns whether the flow's state changed.
     */
    public boolean onGuardianState(GuardianState state) {
        return state.userMustAct() ? activate(OverlayFlow.GUARDIAN)
                : deactivate(OverlayFlow.GUARDIAN);
    }

    private void updateFocus() {
        boolean want = current != null && current.takesInputFocus();
        if (want != focused) {
            focused = want;
            listener.onInputFocusChanged(want);
        }
    }
}
