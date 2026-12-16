package io.github.bubbagum88.questshell.service.alerts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import io.github.bubbagum88.questshell.core.services.Alerts;
import io.github.bubbagum88.questshell.core.services.Alerts.Kind;

public class AlertArbiterTest {
    private final List<String> log = new ArrayList<>();
    private final AlertArbiter arbiter = new AlertArbiter(new AlertArbiter.Screen() {
        @Override public void show(Alerts.Alert a) { log.add("show " + a.kind); }
        @Override public void hide(Alerts.Alert a) { log.add("hide " + a.kind); }
    });

    private static Alerts.Alert alert(Kind k) {
        return new Alerts.Alert(k, "", 0, 0, !k.critical());
    }

    @Test public void moreSevereReplaces() {
        assertTrue(arbiter.raise(alert(Kind.CONTROLLER_OVERHEAT)));
        assertTrue(arbiter.raise(alert(Kind.EXTERNAL_TEMPERATURE)));
        assertEquals("[show CONTROLLER_OVERHEAT, hide CONTROLLER_OVERHEAT, show EXTERNAL_TEMPERATURE]", log.toString());
        assertEquals(Kind.EXTERNAL_TEMPERATURE, arbiter.level());
    }

    @Test public void equalSeverityDoesNotReplace() {
        assertTrue(arbiter.raise(alert(Kind.CONTROLLER_OVERHEAT)));
        assertFalse(arbiter.raise(alert(Kind.FAN_MALFUNCTION)));
        assertFalse(arbiter.raise(alert(Kind.CONTROLLER_OVERHEAT)));
        assertEquals(Kind.CONTROLLER_OVERHEAT, arbiter.shown().kind);
    }

    @Test public void lessSevereIgnored() {
        arbiter.raise(alert(Kind.SOC_TEMPERATURE));
        assertFalse(arbiter.raise(alert(Kind.EXTERNAL_TEMPERATURE)));
        assertFalse(arbiter.raise(alert(Kind.BATTERY_TEMPERATURE)));
    }

    @Test public void dismissReturnsToNone() {
        Alerts.Alert a = alert(Kind.EXTERNAL_TEMPERATURE);
        arbiter.raise(a);
        assertTrue(arbiter.clear(a));
        assertNull(arbiter.level());
        assertTrue(arbiter.raise(alert(Kind.CONTROLLER_OVERHEAT)));
    }

    @Test public void staleDismissIgnored() {
        Alerts.Alert first = alert(Kind.CONTROLLER_OVERHEAT);
        arbiter.raise(first);
        arbiter.raise(alert(Kind.EXTERNAL_TEMPERATURE));
        assertFalse(arbiter.clear(first));
        assertEquals(Kind.EXTERNAL_TEMPERATURE, arbiter.level());
    }

    @Test public void criticalStays() {
        Alerts.Alert a = alert(Kind.BATTERY_TEMPERATURE);
        arbiter.raise(a);
        assertFalse(arbiter.clear(a));
        assertEquals(Kind.BATTERY_TEMPERATURE, arbiter.level());
    }

    @Test public void levelOnlyBlocksEqualWithoutShowing() {
        assertTrue(arbiter.moveTo(Kind.FAN_MALFUNCTION));
        assertNull(arbiter.shown());
        assertFalse(arbiter.raise(alert(Kind.CONTROLLER_OVERHEAT)));
        assertTrue(log.isEmpty());
    }
}
