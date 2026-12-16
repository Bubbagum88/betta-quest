package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ShellDestinationTest {

    @Test public void bettaScreensAreSupported() {
        assertTrue(ShellDestination.HOME.supported());
        assertTrue(ShellDestination.LIBRARY.supported());
        assertTrue(ShellDestination.QUICK_SETTINGS.supported());
        assertTrue(ShellDestination.SETTINGS.supported());
        assertTrue(ShellDestination.NOTIFICATIONS.supported());
    }

    @Test public void recognisedButUnbuiltScreensAreNotSupported() {
        assertFalse(ShellDestination.STORE.supported());
        assertFalse(ShellDestination.WIFI.supported());
        assertFalse(ShellDestination.KEYBOARD.supported());
    }

    @Test public void fromDestinationMapsKnownNames() {
        assertEquals(ShellDestination.LIBRARY, ShellDestination.fromDestination("library"));
        assertEquals(ShellDestination.QUICK_SETTINGS, ShellDestination.fromDestination("quick_settings"));
        assertEquals(ShellDestination.BLUETOOTH, ShellDestination.fromDestination("bluetooth"));
    }

    @Test public void fromDestinationUnknownOrEmptyIsUnknown() {
        assertEquals(ShellDestination.UNKNOWN, ShellDestination.fromDestination("something_new"));
        assertEquals(ShellDestination.UNKNOWN, ShellDestination.fromDestination(""));
        assertEquals(ShellDestination.UNKNOWN, ShellDestination.fromDestination(null));
    }

    @Test public void theEmptyNameNeverMatchesUnknownsOwnBlankDestination() {
        // UNKNOWN carries "" as its destination; an empty lookup must not resolve to it.
        assertEquals(ShellDestination.UNKNOWN, ShellDestination.fromDestination(""));
        assertEquals("", ShellDestination.UNKNOWN.destination());
        assertFalse(ShellDestination.UNKNOWN.supported());
    }

    @Test public void fromRouteReadsAShellRoute() {
        assertEquals(ShellDestination.LIBRARY,
                ShellDestination.fromRoute(Route.parse("systemux://library")));
        assertEquals(ShellDestination.QUICK_SETTINGS,
                ShellDestination.fromRoute(Route.parse("systemux://quick_settings")));
    }

    @Test public void fromRouteOnAnUnbuiltScreenNamesItUnsupported() {
        ShellDestination d = ShellDestination.fromRoute(Route.parse("systemux://store"));
        assertEquals(ShellDestination.STORE, d);
        assertFalse(d.supported());
    }

    @Test public void fromRouteNullIsUnknown() {
        assertEquals(ShellDestination.UNKNOWN, ShellDestination.fromRoute(null));
    }

    @Test public void fromRouteIgnoresTrailingPathAndQuery() {
        assertEquals(ShellDestination.SETTINGS,
                ShellDestination.fromRoute(Route.parse("systemux://settings/wifi?from=dock#top")));
    }

    @Test public void everyNonUnknownValueHasANonEmptyUniqueName() {
        for (ShellDestination d : ShellDestination.values()) {
            if (d == ShellDestination.UNKNOWN) continue;
            assertFalse("destination must be non-empty: " + d, d.destination().isEmpty());
            assertEquals("round-trips by name: " + d, d, ShellDestination.fromDestination(d.destination()));
        }
    }

    @Test
    public void screensBettaHoldsMapToTheirSurface() {
        assertEquals(Slot.SETTINGS, ShellDestination.SETTINGS.slot());
        assertEquals(Slot.QUICK_SETTINGS, ShellDestination.QUICK_SETTINGS.slot());
        assertEquals(Slot.LIBRARY, ShellDestination.LIBRARY.slot());
        org.junit.Assert.assertNull(ShellDestination.WIFI.slot());
        org.junit.Assert.assertNull(ShellDestination.HOME.slot());
        org.junit.Assert.assertNull(ShellDestination.UNKNOWN.slot());
    }
}
