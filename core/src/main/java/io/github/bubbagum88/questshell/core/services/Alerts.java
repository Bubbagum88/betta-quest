package io.github.bubbagum88.questshell.core.services;

import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The contract between the system alerts service (service-alerts, stream 5)
 * and whatever draws an alert (overlay/dialog UI, stream 4). The service
 * decides WHEN an alert shows and which one wins; a {@link Sink} decides how
 * it looks. With no sink registered the service falls back to an Android
 * notification, which Betta's own toast slot shows.
 *
 * Plain Java on purpose: no Android types, so a UI module can adopt it
 * without depending on service-alerts.
 */
public final class Alerts {
    /** What the user is warned about, in stock's severity order (spec: docs/SERVICE-ALERTS.md). */
    public enum Kind {
        /** A controller reports it is too hot (or its battery is). Severity 1. */
        CONTROLLER_OVERHEAT(1),
        /** The headset's fan reports a fault. Severity 1. */
        FAN_MALFUNCTION(1),
        /** The headset is warm from outside heat (sun, hot room). Severity 2. */
        EXTERNAL_TEMPERATURE(2),
        /** The chip is critically hot; the system shuts down. Severity 3. */
        SOC_TEMPERATURE(3),
        /** The battery is critically hot; the system shuts down. Severity 3. */
        BATTERY_TEMPERATURE(3);

        public final int severity;

        Kind(int severity) { this.severity = severity; }

        /** Critical alerts mean the headset is about to shut down. */
        public boolean critical() { return severity >= 3; }
    }

    /** One alert as shown. {@code detail} is the sender's own word (e.g. the controller event), may be empty. */
    public static final class Alert {
        public final Kind kind;
        public final String detail;
        /** Stock hides the dismiss button this long (ms) so it isn't clicked away by accident; 0 = shown at once. */
        public final long dismissDelayMs;
        /** Stock closes it by itself after this long (ms); 0 = stays until dismissed. */
        public final long autoCloseMs;
        /** False for critical alerts: they stay until the shutdown. */
        public final boolean dismissable;

        public Alert(Kind kind, String detail, long dismissDelayMs, long autoCloseMs, boolean dismissable) {
            this.kind = kind;
            this.detail = detail == null ? "" : detail;
            this.dismissDelayMs = dismissDelayMs;
            this.autoCloseMs = autoCloseMs;
            this.dismissable = dismissable;
        }

        @Override public String toString() { return kind + (detail.isEmpty() ? "" : "(" + detail + ")"); }
    }

    /** Draws alerts. Called on the main thread. */
    public interface Sink {
        /** Show {@code alert}, replacing any alert this sink shows now. */
        void show(Alert alert);
        /** Take {@code alert} down (a more severe one replaced it, or it timed out). */
        void hide(Alert alert);
    }

    /** What a sink tells the service when the user dismissed an alert. */
    public interface Control {
        void dismissed(Alert alert);
    }

    private static final CopyOnWriteArrayList<Sink> SINKS = new CopyOnWriteArrayList<>();
    private static volatile Control control;

    private Alerts() {}

    public static void addSink(Sink sink) { SINKS.addIfAbsent(sink); }
    public static void removeSink(Sink sink) { SINKS.remove(sink); }
    /** The sinks registered now (the service shows on every one). */
    public static Iterable<Sink> sinks() { return SINKS; }
    public static boolean hasSink() { return !SINKS.isEmpty(); }

    /** Set by the service; a sink calls {@link #dismiss} through it. */
    public static void setControl(Control c) { control = c; }

    /** The user dismissed {@code alert}. */
    public static void dismiss(Alert alert) {
        Control c = control;
        if (c != null) c.dismissed(alert);
    }
}
