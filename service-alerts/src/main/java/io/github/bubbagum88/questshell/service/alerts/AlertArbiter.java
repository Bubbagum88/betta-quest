package io.github.bubbagum88.questshell.service.alerts;

import io.github.bubbagum88.questshell.core.services.Alerts;

/**
 * Which alert is up, matching stock's rules: one alert at a time, a new one
 * replaces the current one only when it is MORE severe (equal is not enough),
 * and the level drops back to none only when the alert on screen is
 * dismissed or times out. Critical alerts are never cleared (the headset
 * shuts down). Pure logic; {@link AlertService} drives it on one thread.
 */
final class AlertArbiter {
    /** Shows and hides; the service passes the real sinks, tests a recorder. */
    interface Screen {
        void show(Alerts.Alert alert);
        void hide(Alerts.Alert alert);
    }

    private final Screen screen;
    /** Null is stock's NONE (severity 0). */
    private Alerts.Kind level;
    private Alerts.Alert shown;

    AlertArbiter(Screen screen) { this.screen = screen; }

    Alerts.Kind level() { return level; }
    Alerts.Alert shown() { return shown; }

    private static int severity(Alerts.Kind k) { return k == null ? 0 : k.severity; }

    /**
     * Stock's first step: take the level if {@code kind} is more severe,
     * taking down what is shown. False (and nothing changes) otherwise.
     */
    boolean moveTo(Alerts.Kind kind) {
        if (severity(kind) <= severity(level)) return false;
        level = kind;
        if (shown != null) screen.hide(shown);
        shown = null;
        return true;
    }

    /** Stock's second step: show {@code alert} if its kind still holds the level. */
    boolean show(Alerts.Alert alert) {
        if (alert.kind != level) return false;
        if (shown != null) screen.hide(shown);
        shown = alert;
        screen.show(alert);
        return true;
    }

    /** Both steps, as stock does when a dialog follows at once. */
    boolean raise(Alerts.Alert alert) {
        return moveTo(alert.kind) && show(alert);
    }

    /**
     * The alert went away (dismissed or timed out): back to none, but only if
     * it is still the one shown. Critical alerts stay.
     */
    boolean clear(Alerts.Alert alert) {
        if (alert != shown || alert.kind.critical()) return false;
        screen.hide(alert);
        shown = null;
        level = null;
        return true;
    }
}
