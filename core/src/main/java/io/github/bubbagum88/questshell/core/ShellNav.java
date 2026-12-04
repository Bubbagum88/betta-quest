package io.github.bubbagum88.questshell.core;

/**
 * The executor side of routing: what actually happens once {@link ShellRouter}
 * has decided. A host (Betta's screen, the panel service, Betta Home) provides
 * an implementation that opens views, shows dialogs and starts activities; the
 * routing decision itself stays pure ({@link ShellRouter}) and is driven onto
 * one of these calls by {@link ShellDispatcher}.
 *
 * <p>Keeping this an interface means the decision logic is tested against a
 * fake nav with no Android, and each host wires the calls to its own context
 * (on Betta Home, for instance, a launch must start on the headset's main
 * display, not inside Home's private panel display).
 */
public interface ShellNav {

    /**
     * Open a shell screen Betta owns ({@code destination.supported()} is true).
     * The originating {@code route} is passed too so the host can honour a
     * trailing path (e.g. {@code settings/wifi}).
     */
    void openScreen(ShellDestination destination, Route route);

    /** Show a system dialog (modal or on a non-modal host, per its type). */
    void showDialog(SystemDialog dialog);

    /** Launch an app window; the route carries the package and activity. */
    void launchApp(Route route);

    /**
     * Hand the route to Meta's VrShell because Betta has no screen for it yet.
     * On a device without VrShell this is where a host reports the route went
     * nowhere.
     */
    void handToMeta(Route route);
}
