package io.github.bubbagum88.questshell.core;

/**
 * Decides what Betta does with a route, as pure logic a thin executor acts on.
 *
 * <p>This is Betta's own version of the spec-44 ShellControl split: one router
 * reads an incoming request and, by its {@link Route.Kind} and destination,
 * says whether Betta opens a screen it owns, shows a {@link SystemDialog},
 * launches an app, or hands the route to Meta's VrShell ({@link MetaShell})
 * because Betta has no screen for it yet. Keeping the decision here (and off
 * Android) means a feature, the panel service and a test all route the same
 * way; the layer that acts on a {@link Decision} — open a view, show a dialog,
 * start an activity — is separate.
 *
 * <p>Pure logic, no Android, unit-tested ({@code ShellRouterTest}).
 */
public final class ShellRouter {

    /** What Betta should do with a route. */
    public enum Action {
        /** Open a Betta shell screen Betta implements (see {@link #destination}). */
        OPEN_SCREEN,
        /** Show a system dialog (see {@link #dialog}). */
        SHOW_DIALOG,
        /** Launch an app window (the route carries the package and activity). */
        LAUNCH_APP,
        /** Betta has no screen for this; hand the route to Meta's VrShell. */
        HAND_TO_META,
        /** Nothing to do (an empty or unparseable route). */
        IGNORE
    }

    /** A router decision: an {@link Action} plus whichever payload it needs. */
    public static final class Decision {
        private final Action action;
        private final Route route;
        private final ShellDestination destination;
        private final SystemDialog dialog;

        private Decision(Action action, Route route, ShellDestination destination, SystemDialog dialog) {
            this.action = action;
            this.route = route;
            this.destination = destination;
            this.dialog = dialog;
        }

        public Action action() { return action; }

        /** The route this decision was made from. */
        public Route route() { return route; }

        /**
         * The Betta screen to open, for {@link Action#OPEN_SCREEN}; otherwise
         * {@link ShellDestination#UNKNOWN}.
         */
        public ShellDestination destination() { return destination; }

        /** The dialog to show, for {@link Action#SHOW_DIALOG}; otherwise null. */
        public SystemDialog dialog() { return dialog; }

        @Override public String toString() {
            return "Decision{" + action
                    + (destination != ShellDestination.UNKNOWN ? " " + destination : "")
                    + (dialog != null ? " " + dialog : "")
                    + " from " + route + "}";
        }
    }

    private ShellRouter() {}

    /** The decision for a route string (parsed with {@link Route#parse}). */
    public static Decision route(String input) {
        return route(Route.parse(input));
    }

    /** The decision for an already-parsed route. */
    public static Decision route(Route route) {
        if (route == null) {
            return new Decision(Action.IGNORE, Route.parse(null), ShellDestination.UNKNOWN, null);
        }
        switch (route.kind()) {
            case SHELL: {
                ShellDestination d = ShellDestination.fromRoute(route);
                if (d.supported()) {
                    return new Decision(Action.OPEN_SCREEN, route, d, null);
                }
                // Recognised but unbuilt, or unknown: let Meta's shell handle it.
                return new Decision(Action.HAND_TO_META, route, d, null);
            }
            case DIALOG:
                return new Decision(Action.SHOW_DIALOG, route, ShellDestination.UNKNOWN,
                        SystemDialog.forRoute(route));
            case LAUNCH:
                return new Decision(Action.LAUNCH_APP, route, ShellDestination.UNKNOWN, null);
            case GUARDIAN:
                // Betta has no Guardian (boundary) screen yet; Meta owns it.
                return new Decision(Action.HAND_TO_META, route, ShellDestination.UNKNOWN, null);
            case UNKNOWN:
            default:
                return new Decision(Action.IGNORE, route, ShellDestination.UNKNOWN, null);
        }
    }
}
