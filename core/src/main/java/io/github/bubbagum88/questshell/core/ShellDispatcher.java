package io.github.bubbagum88.questshell.core;

/**
 * Drives a routing {@link ShellRouter.Decision} onto a {@link ShellNav}: this
 * is the join between "what a route means" (pure) and "what the host does about
 * it" (Android). A host builds one with its own nav and calls {@link
 * #dispatch(String)} with an incoming {@code systemux://} / {@code betta://}
 * link.
 *
 * <p>The mapping itself is pure and unit-tested ({@code ShellDispatcherTest})
 * against a recording nav; the host's nav is the only Android part.
 */
public final class ShellDispatcher {

    private final ShellNav nav;

    public ShellDispatcher(ShellNav nav) {
        if (nav == null) throw new IllegalArgumentException("nav == null");
        this.nav = nav;
    }

    /** Route a link string and act on it. Returns the action taken. */
    public ShellRouter.Action dispatch(String route) {
        return dispatch(ShellRouter.route(route));
    }

    /** Route an already-parsed route and act on it. Returns the action taken. */
    public ShellRouter.Action dispatch(Route route) {
        return dispatch(ShellRouter.route(route));
    }

    /** Act on a decision the router already made. Returns the action taken. */
    public ShellRouter.Action dispatch(ShellRouter.Decision decision) {
        switch (decision.action()) {
            case OPEN_SCREEN:
                nav.openScreen(decision.destination(), decision.route());
                break;
            case SHOW_DIALOG:
                nav.showDialog(decision.dialog());
                break;
            case LAUNCH_APP:
                nav.launchApp(decision.route());
                break;
            case HAND_TO_META:
                nav.handToMeta(decision.route());
                break;
            case IGNORE:
            default:
                break;
        }
        return decision.action();
    }
}
