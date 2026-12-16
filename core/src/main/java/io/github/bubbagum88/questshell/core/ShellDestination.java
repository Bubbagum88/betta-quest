package io.github.bubbagum88.questshell.core;

/**
 * The Betta shell screens a {@link Route.Kind#SHELL} route can open, and
 * whether Betta has a screen for it yet.
 *
 * <p>This turns a route's destination string (from the well-known catalog of
 * Betta's shell-behaviour spec 40) into a value a feature can switch on. Betta
 * only has a few screens today (the dock/home, the library, quick settings,
 * settings and notifications); the rest of Meta's destinations are recognised so a router can
 * tell "a screen Betta owns" from "hand this to Meta for now" ({@link
 * MetaShell}) rather than dropping it.
 *
 * <p>Pure logic, no Android, unit-tested ({@code ShellDestinationTest}).
 */
public enum ShellDestination {
    // Screens Betta implements today (a feature module exists).
    HOME("home", true),
    LIBRARY("library", true),
    QUICK_SETTINGS("quick_settings", true),
    SETTINGS("settings", true),
    NOTIFICATIONS("notifications", true),
    PROFILE("profile", true),
    /** Betta's sharing panel (spec 22); a host with no panel for it still hands it to Meta. */
    SHARING("sharing", true),

    // Recognised destinations Betta does not have a screen for yet. Kept so a
    // router can fall back to Meta instead of dropping the route.
    STORE("store", false),
    PEOPLE("people", false),
    PARTIES("parties", false),
    BROWSER("browser", false),
    FILE("file", false),
    GALLERY("gallery", false),
    SEARCH("search", false),
    STORAGE_MANAGER("storage_manager", false),
    KEYBOARD("keyboard", false),
    CONTROLLER("controller", false),
    WIFI("wifi", false),
    BLUETOOTH("bluetooth", false),

    /** A destination Betta does not recognise at all. */
    UNKNOWN("", false);

    private final String destination;
    private final boolean supported;

    ShellDestination(String destination, boolean supported) {
        this.destination = destination;
        this.supported = supported;
    }

    /** The route destination string this maps to, e.g. {@code quick_settings}. */
    public String destination() { return destination; }

    /** Whether Betta has a screen for this destination today. */
    public boolean supported() { return supported; }

    /**
     * The surface a layout shows for this destination, or null when Betta has
     * no page for it. A host that shows every surface on one screen (Home,
     * the flat screen) opens the destination by selecting this page.
     */
    public Slot slot() {
        switch (this) {
            case LIBRARY: return Slot.LIBRARY;
            case QUICK_SETTINGS: return Slot.QUICK_SETTINGS;
            case SETTINGS: return Slot.SETTINGS;
            case NOTIFICATIONS: return Slot.NOTIFICATIONS;
            case PROFILE: return Slot.PROFILE;
            default: return null;
        }
    }

    /** The destination named by a route, or {@link #UNKNOWN}. */
    public static ShellDestination fromRoute(Route route) {
        if (route == null) return UNKNOWN;
        return fromDestination(route.destination());
    }

    /** The destination with this name, or {@link #UNKNOWN}. */
    public static ShellDestination fromDestination(String name) {
        if (name == null || name.isEmpty()) return UNKNOWN;
        for (ShellDestination d : values()) {
            if (d != UNKNOWN && d.destination.equals(name)) return d;
        }
        return UNKNOWN;
    }
}
