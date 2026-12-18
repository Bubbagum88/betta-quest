package io.github.bubbagum88.questshell.service.library;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;

import org.junit.Test;

import io.github.bubbagum88.questshell.core.services.Library;

public class LibraryRulesTest {

    private static Library.App app(boolean vr, String tracking) {
        return new Library.App("com.example.game", "Game", 7, "1.2", 1234,
                LibraryRules.platform(vr), tracking, vr, false, null, 10, 20);
    }

    @Test public void listsOnlyEnabledLaunchableOthers() {
        assertTrue(LibraryRules.listed(true, false, true, false));
        assertTrue(LibraryRules.listed(true, false, false, true));    // VR category only
        assertFalse(LibraryRules.listed(true, false, false, false));  // nothing to launch
        assertFalse(LibraryRules.listed(false, false, true, true));   // disabled
        assertFalse(LibraryRules.listed(true, true, true, true));     // Betta itself
    }

    @Test public void gearVrModes() {
        assertTrue(LibraryRules.gearVrMode("vr_only"));
        assertTrue(LibraryRules.gearVrMode("dual"));
        assertFalse(LibraryRules.gearVrMode("2d"));
        assertFalse(LibraryRules.gearVrMode(null));
    }

    // Guardian reads "ANDROID" as a flat app, so VR apps must never get it.
    @Test public void platformValuesAreStocks() {
        assertEquals("ANDROID_6DOF", LibraryRules.platform(true));
        assertEquals("ANDROID", LibraryRules.platform(false));
    }

    @Test public void headTrackingFromManifestFeature() {
        assertEquals("REQUIRE_6DOF", LibraryRules.headTracking(true, Boolean.TRUE));
        assertEquals("ALLOW_6DOF", LibraryRules.headTracking(true, Boolean.FALSE));
        assertEquals("UNKNOWN", LibraryRules.headTracking(true, null));
        assertEquals("UNKNOWN", LibraryRules.headTracking(false, Boolean.TRUE));
    }

    @Test public void fullRowsOnlyForRootSystemOrSelf() {
        assertTrue(LibraryRules.mayReadFull(0, 10037));
        assertTrue(LibraryRules.mayReadFull(1000, 10037));
        assertTrue(LibraryRules.mayReadFull(10037, 10037));
        assertFalse(LibraryRules.mayReadFull(10099, 10037));
        assertFalse(LibraryRules.mayReadFull(2000, 10037));   // adb shell without su
    }

    @Test public void routes() {
        assertEquals(LibraryRules.Route.APPS, LibraryRules.route(Collections.singletonList("apps")));
        assertEquals(LibraryRules.Route.APP, LibraryRules.route(Arrays.asList("apps", "com.a")));
        assertEquals(LibraryRules.Route.PUBLIC_APPS, LibraryRules.route(Arrays.asList("public", "apps")));
        assertEquals(LibraryRules.Route.PUBLIC_APP,
                LibraryRules.route(Arrays.asList("public", "apps", "com.a")));
        assertNull(LibraryRules.route(Collections.emptyList()));
        assertNull(LibraryRules.route(Collections.singletonList("public")));
        assertNull(LibraryRules.route(Arrays.asList("apps", "com.a", "x")));
        assertNull(LibraryRules.route(Collections.singletonList("assets")));
    }

    // Stock's public cursor: platform, head_tracking, system_ui_as_overlay_mode, in that order.
    @Test public void publicRowMatchesStockColumns() {
        assertArrayEquals(new String[]{"platform", "head_tracking", "system_ui_as_overlay_mode"},
                LibraryRules.PUBLIC_COLUMNS);
        assertArrayEquals(new Object[]{"ANDROID_6DOF", "REQUIRE_6DOF", null},
                LibraryRules.publicRow(app(true, "REQUIRE_6DOF")));
    }

    @Test public void appRowFillsEveryColumn() {
        Object[] row = LibraryRules.appRow(app(false, "UNKNOWN"));
        assertEquals(LibraryRules.APP_COLUMNS.length, row.length);
        int status = Arrays.asList(LibraryRules.APP_COLUMNS).indexOf("status");
        assertEquals("INSTALLED", row[status]);
        assertEquals("com.example.game", row[0]);
        assertEquals(7L, row[2]);
        int platform = Arrays.asList(LibraryRules.APP_COLUMNS).indexOf("platform");
        assertEquals("ANDROID", row[platform]);
    }
}
