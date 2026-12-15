package io.github.bubbagum88.questshell.core;

import java.util.EnumSet;
import java.util.Set;

/**
 * The over-game overlay's flow state machine (spec 42, sections 2 to 3), pure
 * logic. A request turns a flow on; the flow stays until it is deactivated.
 * Input focus (spec 42's {@code setOverlayInputFocus}) is held while any active
 * flow takes it, and the listener hears only changes.
 *
 * <p>The overlay also tracks the primary package, the last app that is not a
 * system surface, so flows can behave per app (spec 42, section 3).
 *
 * <p>Drawing the overlay over a running app is the compositor's job and
 * depends on the runtime; this class does not do it.
 */
public final class OverlayFlowController {

    public interface Listener {
        void onFlowChanged(OverlayFlow flow, boolean active);
        void onInputFocusChanged(boolean focused);
    }

    private final Set<String> systemPackages;
    private final Listener listener;
    private final Set<OverlayFlow> active = EnumSet.noneOf(OverlayFlow.class);
    private boolean focused;
    private String primaryPackage;

    public OverlayFlowController(Set<String> systemPackages, Listener listener) {
        this.systemPackages = systemPackages;
        this.listener = listener;
    }

    /** Turn a flow on. Returns false if it already was. */
    public boolean activate(OverlayFlow flow) {
        if (!active.add(flow)) return false;
        listener.onFlowChanged(flow, true);
        updateFocus();
        return true;
    }

    /** Turn a flow off. Returns false if it was not on. */
    public boolean deactivate(OverlayFlow flow) {
        if (!active.remove(flow)) return false;
        listener.onFlowChanged(flow, false);
        updateFocus();
        return true;
    }

    public boolean isActive(OverlayFlow flow) { return active.contains(flow); }

    public boolean hasInputFocus() { return focused; }

    /** The app in front changed. System surfaces never replace the primary package. */
    public void onForegroundPackage(String pkg) {
        if (pkg == null || systemPackages.contains(pkg)) return;
        primaryPackage = pkg;
    }

    /** The last non-system app seen, or null. */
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
        boolean want = false;
        for (OverlayFlow f : active) want |= f.takesInputFocus();
        if (want != focused) {
            focused = want;
            listener.onInputFocusChanged(want);
        }
    }
}
