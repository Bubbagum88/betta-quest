package io.github.bubbagum88.questshell.core;

/**
 * A system dialog Betta can show, as a type plus how it behaves.
 *
 * <p>From Betta's shell-behaviour spec 44: the stock shell drives dialogs
 * through a controller that gives each dialog a <em>type</em>, shows it either
 * modally (exclusive, taking input focus) or on a non-modal host, and can hold
 * a pending launch behind a dialog (the "launch check" — e.g. an app that
 * needs a controller won't open until the dialog is answered). This is Betta's
 * own small, account-free version of that: the dialog <em>types</em> Betta
 * keeps, whether each is modal, whether it gates a launch, and the pending
 * route to run when a gating dialog is confirmed.
 *
 * <p>Betta keeps only the dialogs it needs and drops Meta's managed-device
 * ({@code mvan-*}), social, abuse-report and entitlement-sharing dialogs
 * (spec 44, "our deliberate changes"). Pure logic, no Android, unit-tested
 * ({@code SystemDialogTest}); the UI that renders a dialog is a separate
 * layer.
 */
public final class SystemDialog {

    /** The dialogs Betta shows. */
    public enum Type {
        /** Confirm leaving / exiting (modal). */
        EXIT(true, false),
        /** An app needs a controller but hands are active — holds the launch. */
        CONTROLLER_REQUIRED(true, true),
        /** The app can't run in the current mode — holds the launch. */
        APP_INCOMPATIBLE(true, true),
        /** PC Link became available (non-modal notice). */
        LINK_AVAILABLE(false, false),
        /** PC Link disconnected (non-modal notice). */
        LINK_DISCONNECTED(false, false),
        /** A physical tracked keyboard connected (non-modal notice). */
        KEYBOARD_CONNECTED(false, false),
        /** Not enough storage to download/install (modal). */
        LOW_STORAGE(true, false),
        /** Any other dialog Betta chooses to show (modal). */
        GENERIC(true, false);

        private final boolean modal;
        private final boolean gatesLaunch;

        Type(boolean modal, boolean gatesLaunch) {
            this.modal = modal;
            this.gatesLaunch = gatesLaunch;
        }

        /** Whether this dialog takes input focus (exclusive) vs a non-modal host. */
        public boolean modal() { return modal; }

        /** Whether this dialog holds a pending launch until it is confirmed. */
        public boolean gatesLaunch() { return gatesLaunch; }

        /**
         * Maps a {@code systemux://dialog/<name>} name to a Betta type. Names
         * Betta drops (managed-device, social, abuse, re-auth, entitlement)
         * and any unknown name fall to {@link #GENERIC}.
         */
        public static Type fromName(String dialogName) {
            if (dialogName == null) return GENERIC;
            switch (dialogName) {
                case "exit":
                    return EXIT;
                case "app_launch_blocked_controller_required":
                    return CONTROLLER_REQUIRED;
                case "app_mode_incompat":
                    return APP_INCOMPATIBLE;
                case "app-download-failure-low-storage":
                    return LOW_STORAGE;
                case "oculus_link_available":
                    return LINK_AVAILABLE;
                case "oculus_link_disconnected":
                    return LINK_DISCONNECTED;
                case "physical-tracked-keyboard-connected":
                    return KEYBOARD_CONNECTED;
                default:
                    return GENERIC;
            }
        }
    }

    private final Type type;
    private final Route pendingLaunch; // the launch to run when a gating dialog is confirmed, or null
    private final String name;         // the route's dialog name, or null

    private SystemDialog(Type type, Route pendingLaunch, String name) {
        this.type = type;
        this.pendingLaunch = pendingLaunch;
        this.name = name;
    }

    /** A dialog of this type with no pending launch. */
    public static SystemDialog of(Type type) {
        return new SystemDialog(type == null ? Type.GENERIC : type, null, null);
    }

    /**
     * The dialog named by a {@link Route.Kind#DIALOG} route, e.g.
     * {@code systemux://dialog/exit}. A non-dialog route yields a
     * {@link Type#GENERIC} dialog.
     */
    public static SystemDialog forRoute(Route route) {
        if (route == null || route.kind() != Route.Kind.DIALOG) {
            return of(Type.GENERIC);
        }
        String name = route.dialogName();
        return new SystemDialog(Type.fromName(name), null, name);
    }

    /** The name the route gave, e.g. {@code exit}, or null for a dialog made from a type. */
    public String name() { return name; }

    /**
     * The common dialog id a dialog host renders (spec 18:
     * {@code common_system_dialog_<name>}, underscores), or null with no name.
     * Route names sometimes use dashes ({@code app-download-failure-low-storage}).
     */
    public String commonId() {
        if (name == null || name.isEmpty()) return null;
        return SystemDialogCatalog.COMMON_PREFIX + name.replace('-', '_');
    }

    public Type type() { return type; }

    public boolean modal() { return type.modal(); }

    public boolean gatesLaunch() { return type.gatesLaunch(); }

    /** The launch held behind this dialog, or null if none. */
    public Route pendingLaunch() { return pendingLaunch; }

    /** Whether a launch is currently held behind this dialog. */
    public boolean hasPendingLaunch() { return pendingLaunch != null; }

    /**
     * Returns a copy of this dialog holding {@code launch} to run when it is
     * confirmed. Only meaningful for a {@link Type#gatesLaunch()} dialog; for
     * any other type the launch is ignored (a non-gating dialog never defers a
     * launch), so the dialog is returned unchanged.
     */
    public SystemDialog withPendingLaunch(Route launch) {
        if (!type.gatesLaunch() || launch == null) return this;
        return new SystemDialog(type, launch, name);
    }

    @Override public String toString() {
        return "SystemDialog{" + type + (name != null ? " " + name : "") + (modal() ? " modal" : " non-modal")
                + (hasPendingLaunch() ? " gating " + pendingLaunch : "") + "}";
    }
}
