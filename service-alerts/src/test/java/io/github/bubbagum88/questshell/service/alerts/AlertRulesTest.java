package io.github.bubbagum88.questshell.service.alerts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import io.github.bubbagum88.questshell.core.services.Alerts.Kind;

/** Each case is a row of the table in docs/SERVICE-ALERTS.md (stock v50's alert receiver). */
public class AlertRulesTest {
    private static final AlertRules.Config BOTH = new AlertRules.Config(true, true);
    private static final AlertRules.Config NO_FAN_CHECK = new AlertRules.Config(false, true);
    private static final AlertRules.Config NO_WARN = new AlertRules.Config(true, false);

    private static AlertRules.Event ev(String action, int status) {
        return new AlertRules.Event(action, status, null, false, 1, false);
    }

    private static Kind kind(AlertRules.Event e, AlertRules.Config c) {
        return AlertRules.decide(e, c).kind;
    }

    @Test public void batteryOnlyAtShutdown() {
        assertNull(kind(ev(AlertRules.ACTION_BATTERY_OVERHEAT, 5), BOTH));
        assertEquals(Kind.BATTERY_TEMPERATURE, kind(ev(AlertRules.ACTION_BATTERY_OVERHEAT, 6), BOTH));
    }

    @Test public void externalWithWorkingFanIsAWarningEvenAtShutdown() {
        assertEquals(Kind.EXTERNAL_TEMPERATURE, kind(ev(AlertRules.ACTION_EXTERNAL_TEMP, 6), BOTH));
        assertEquals(Kind.EXTERNAL_TEMPERATURE, kind(ev(AlertRules.ACTION_EXTERNAL_TEMP, 3), BOTH));
    }

    @Test public void externalBelowSevereNothing() {
        assertNull(kind(ev(AlertRules.ACTION_EXTERNAL_TEMP, 2), BOTH));
        assertNull(kind(ev(AlertRules.ACTION_EXTERNAL_TEMP, 0), BOTH));
    }

    @Test public void severeNeedsTheWarningSwitchShutdownDoesNot() {
        assertNull(kind(ev(AlertRules.ACTION_EXTERNAL_TEMP, 4), NO_WARN));
        assertEquals(Kind.EXTERNAL_TEMPERATURE, kind(ev(AlertRules.ACTION_EXTERNAL_TEMP, 6), NO_WARN));
    }

    @Test public void faultyFanOrNoFanCheckBlamesTheChip() {
        AlertRules.Event faulty = new AlertRules.Event(AlertRules.ACTION_EXTERNAL_TEMP, 3, null, false, 1, true);
        assertEquals(Kind.SOC_TEMPERATURE, kind(faulty, BOTH));
        assertEquals(Kind.SOC_TEMPERATURE, kind(ev(AlertRules.ACTION_EXTERNAL_TEMP, 3), NO_FAN_CHECK));
    }

    @Test public void controllerEvent() {
        AlertRules.Event hot = new AlertRules.Event(AlertRules.ACTION_CONTROLLER_THERMAL, 0, "battery_shutdown", false, 1, false);
        AlertRules.Decision d = AlertRules.decide(hot, BOTH);
        assertEquals(Kind.CONTROLLER_OVERHEAT, d.kind);
        assertEquals("battery_shutdown", d.detail);
        assertTrue(AlertRules.controllerBattery(d.detail));
        assertNull(kind(new AlertRules.Event(AlertRules.ACTION_CONTROLLER_THERMAL, 0, "temp_warning", false, 1, false), BOTH));
        assertNull(kind(new AlertRules.Event(AlertRules.ACTION_CONTROLLER_THERMAL, 0, "", false, 1, false), BOTH));
        assertNull(kind(new AlertRules.Event(AlertRules.ACTION_CONTROLLER_THERMAL, 0, null, false, 1, false), BOTH));
    }

    @Test public void fanFirstWarningShowsAndClosesDialogs() {
        AlertRules.Decision d = AlertRules.decide(
                new AlertRules.Event(AlertRules.ACTION_FAN_MALFUNCTION, 0, null, true, 1, false), BOTH);
        assertEquals(Kind.FAN_MALFUNCTION, d.kind);
        assertFalse(d.levelOnly);
        assertTrue(d.closeSystemDialogs);
    }

    @Test public void fanLaterWarningTakesTheLevelOnly() {
        AlertRules.Decision d = AlertRules.decide(
                new AlertRules.Event(AlertRules.ACTION_FAN_MALFUNCTION, 0, null, true, 2, false), BOTH);
        assertEquals(Kind.FAN_MALFUNCTION, d.kind);
        assertTrue(d.levelOnly);
    }

    @Test public void fanNormalNothing() {
        assertNull(kind(new AlertRules.Event(AlertRules.ACTION_FAN_MALFUNCTION, 0, null, false, 1, false), BOTH));
    }

    @Test public void otherActionsNothing() {
        assertNull(kind(ev("android.intent.action.BATTERY_LOW", 6), BOTH));
        assertNull(kind(ev(null, 6), BOTH));
    }

    @Test public void alertTimings() {
        assertEquals(10_000, AlertRules.alertFor(AlertRules.decide(new AlertRules.Event(
                AlertRules.ACTION_CONTROLLER_THERMAL, 0, "shutdown", false, 1, false), BOTH)).autoCloseMs);
        assertEquals(10_000, AlertRules.alertFor(AlertRules.decide(new AlertRules.Event(
                AlertRules.ACTION_FAN_MALFUNCTION, 0, null, true, 1, false), BOTH)).dismissDelayMs);
        assertFalse(AlertRules.alertFor(AlertRules.decide(ev(AlertRules.ACTION_BATTERY_OVERHEAT, 6), BOTH)).dismissable);
        assertTrue(AlertRules.alertFor(AlertRules.decide(ev(AlertRules.ACTION_EXTERNAL_TEMP, 6), BOTH)).dismissable);
    }
}
