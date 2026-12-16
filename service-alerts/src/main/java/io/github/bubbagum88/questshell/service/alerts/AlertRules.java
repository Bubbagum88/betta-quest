package io.github.bubbagum88.questshell.service.alerts;

import io.github.bubbagum88.questshell.core.services.Alerts;

/**
 * Which alert a system broadcast asks for, as stock's alert service decides
 * it (docs/SERVICE-ALERTS.md has the table and the source). Pure: the
 * service reads the intent into an {@link Event} and acts on the
 * {@link Decision}.
 */
final class AlertRules {
    // The broadcasts stock's alert service listens for (interop names, as sent).
    static final String ACTION_BATTERY_OVERHEAT = "com.oculus.intent.action.battery_overheat";
    static final String ACTION_EXTERNAL_TEMP = "com.oculus.intent.action.external_temp_overheat_warning";
    static final String ACTION_FAN_MALFUNCTION = "com.oculus.intent.action.fan_malfunction";
    static final String ACTION_CONTROLLER_THERMAL = "com.oculus.os.cm.REMOTE_THERMAL_SHUTDOWN";
    static final String EXTRA_THERMAL_STATUS = "thermal_status";
    static final String EXTRA_EVENT = "Event";
    static final String EXTRA_MALFUNCTIONING = "EXTRA_MALFUNCTIONING";
    static final String EXTRA_WARN_COUNT = "EXTRA_WARN_COUNT";

    /** android.os.PowerManager.THERMAL_STATUS_SEVERE and _SHUTDOWN. */
    static final int THERMAL_SEVERE = 3, THERMAL_SHUTDOWN = 6;

    /** Stock's timings (ms). */
    static final long CONTROLLER_AUTO_CLOSE_MS = 10_000, FAN_DISMISS_DELAY_MS = 10_000,
            CRITICAL_SHUTDOWN_MS = 30_000;

    /** Device settings stock reads from its own resources (values: see docs). */
    static final class Config {
        /** The headset has a fan worth checking before blaming outside heat. */
        final boolean checkFanMalfunction;
        /** Warn already at SEVERE, not only at SHUTDOWN. */
        final boolean showOverheatWarning;

        Config(boolean checkFanMalfunction, boolean showOverheatWarning) {
            this.checkFanMalfunction = checkFanMalfunction;
            this.showOverheatWarning = showOverheatWarning;
        }
    }

    /** A broadcast, read. Missing extras take stock's defaults. */
    static final class Event {
        final String action;
        final int thermalStatus;        // default 0
        final String controllerEvent;   // may be null
        final boolean malfunctioning;   // default false
        final long warnCount;           // default 1
        /** The last sticky fan_malfunction broadcast said the fan is faulty. */
        final boolean fanStickyMalfunctioning;

        Event(String action, int thermalStatus, String controllerEvent, boolean malfunctioning,
              long warnCount, boolean fanStickyMalfunctioning) {
            this.action = action;
            this.thermalStatus = thermalStatus;
            this.controllerEvent = controllerEvent;
            this.malfunctioning = malfunctioning;
            this.warnCount = warnCount;
            this.fanStickyMalfunctioning = fanStickyMalfunctioning;
        }
    }

    /** What to do. {@code kind == null}: nothing. */
    static final class Decision {
        final Alerts.Kind kind;
        /**
         * Take the level but show nothing. Stock takes the fan level before it
         * checks the warning count, so a repeat fan fault holds the level with
         * no alert on screen (kept as stock; see docs).
         */
        final boolean levelOnly;
        /** Close other system dialogs first (stock does for the fan alert). */
        final boolean closeSystemDialogs;
        final String detail;
        final String why;

        Decision(Alerts.Kind kind, boolean levelOnly, boolean closeSystemDialogs, String detail, String why) {
            this.kind = kind;
            this.levelOnly = levelOnly;
            this.closeSystemDialogs = closeSystemDialogs;
            this.detail = detail;
            this.why = why;
        }

        static Decision none(String why) { return new Decision(null, false, false, "", why); }

        @Override public String toString() {
            return kind == null ? "none (" + why + ")"
                    : kind + (levelOnly ? " level only" : "") + " (" + why + ")";
        }
    }

    private AlertRules() {}

    static Decision decide(Event e, Config c) {
        if (e == null || e.action == null) return Decision.none("no action");
        switch (e.action) {
            case ACTION_FAN_MALFUNCTION:
                if (!e.malfunctioning) return Decision.none("fan normal");
                if (e.warnCount != 1)
                    return new Decision(Alerts.Kind.FAN_MALFUNCTION, true, false, "",
                            "fan fault, warning " + e.warnCount + " (only the first shows)");
                return new Decision(Alerts.Kind.FAN_MALFUNCTION, false, true, "", "fan fault");
            case ACTION_BATTERY_OVERHEAT:
                if (e.thermalStatus != THERMAL_SHUTDOWN)
                    return Decision.none("battery status " + e.thermalStatus + " below shutdown");
                return new Decision(Alerts.Kind.BATTERY_TEMPERATURE, false, false, "", "battery at shutdown");
            case ACTION_CONTROLLER_THERMAL: {
                String ev = e.controllerEvent;
                if (ev == null || ev.isEmpty()) return Decision.none("controller event empty");
                if (ev.contains("warning")) return Decision.none("controller warning only");
                return new Decision(Alerts.Kind.CONTROLLER_OVERHEAT, false, false, ev, "controller " + ev);
            }
            case ACTION_EXTERNAL_TEMP:
                if (e.thermalStatus == THERMAL_SHUTDOWN)
                    return overheat(e, c, "status shutdown");
                if (e.thermalStatus >= THERMAL_SEVERE && c.showOverheatWarning)
                    return overheat(e, c, "status " + e.thermalStatus);
                return Decision.none("status " + e.thermalStatus + " below warning");
            default:
                return Decision.none("not an alert action");
        }
    }

    /**
     * Stock's "is it the room or the headset": with a fan that works, the heat
     * is blamed on the surroundings (a warning); with no fan check, or a
     * faulty fan, it is the chip (critical, shutdown).
     */
    private static Decision overheat(Event e, Config c, String why) {
        if (c.checkFanMalfunction && !e.fanStickyMalfunctioning)
            return new Decision(Alerts.Kind.EXTERNAL_TEMPERATURE, false, false, "", why + ", fan fine");
        return new Decision(Alerts.Kind.SOC_TEMPERATURE, false, false, "",
                why + (c.checkFanMalfunction ? ", fan faulty" : ", no fan check"));
    }

    /** The alert as shown for a decision (timings as stock's dialogs). */
    static Alerts.Alert alertFor(Decision d) {
        switch (d.kind) {
            case CONTROLLER_OVERHEAT:
                return new Alerts.Alert(d.kind, d.detail, 0, CONTROLLER_AUTO_CLOSE_MS, true);
            case FAN_MALFUNCTION:
                return new Alerts.Alert(d.kind, d.detail, FAN_DISMISS_DELAY_MS, 0, true);
            case EXTERNAL_TEMPERATURE:
                return new Alerts.Alert(d.kind, d.detail, 0, 0, true);
            default: // SOC_TEMPERATURE, BATTERY_TEMPERATURE: critical, no button
                return new Alerts.Alert(d.kind, d.detail, 0, 0, false);
        }
    }

    /** True when the controller event is about its battery (stock picks the battery wording then). */
    static boolean controllerBattery(String detail) {
        return detail != null && detail.contains("battery");
    }
}
