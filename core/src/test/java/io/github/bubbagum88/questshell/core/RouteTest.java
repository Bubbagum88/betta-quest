package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class RouteTest {

    @Test public void shellDestinationParses() {
        Route r = Route.parse("systemux://library");
        assertEquals(Route.Kind.SHELL, r.kind());
        assertEquals("library", r.destination());
        assertEquals("", r.path());
    }

    @Test public void underscoreDestinationIsNotRejected() {
        // quick_settings has an underscore, which java.net.URI rejects as a host.
        Route r = Route.parse("systemux://quick_settings");
        assertEquals(Route.Kind.SHELL, r.kind());
        assertEquals("quick_settings", r.destination());
    }

    @Test public void dialogRouteGivesDialogKindAndName() {
        Route r = Route.parse("systemux://dialog/app_launch_blocked_controller_required");
        assertEquals(Route.Kind.DIALOG, r.kind());
        assertEquals("app_launch_blocked_controller_required", r.dialogName());
    }

    @Test public void dialogNameKeepsAMultiSegmentPath() {
        Route r = Route.parse("systemux://dialog/abuse_report_error/unavailable");
        assertEquals(Route.Kind.DIALOG, r.kind());
        assertEquals("abuse_report_error/unavailable", r.dialogName());
    }

    @Test public void guardianRouteGivesGuardianKind() {
        assertEquals(Route.Kind.GUARDIAN, Route.parse("systemux://guardian/adjust").kind());
    }

    @Test public void vrdesktopSchemeIsALaunch() {
        Route r = Route.parse("vrdesktop://com.example.app/.MainActivity?foo=1");
        assertEquals(Route.Kind.LAUNCH, r.kind());
        assertEquals("com.example.app", r.destination());
        assertEquals(".MainActivity", r.path());
    }

    @Test public void queryAndFragmentAreStripped() {
        Route r = Route.parse("systemux://settings/wifi?from=dock#top");
        assertEquals("settings", r.destination());
        assertEquals("wifi", r.path());
    }

    @Test public void schemeIsOptionalAndCaseInsensitive() {
        assertEquals("library", Route.parse("library").destination());
        assertEquals(Route.Kind.SHELL, Route.parse("library").kind());
        assertEquals("settings", Route.parse("SYSTEMUX://Settings").destination());
    }

    @Test public void bettaSchemeParsesLikeSystemux() {
        assertEquals(Route.Kind.DIALOG, Route.parse("betta://dialog/exit").kind());
        assertEquals("exit", Route.parse("betta://dialog/exit").dialogName());
    }

    @Test public void emptyOrNullIsUnknownAndDoesNotThrow() {
        assertEquals(Route.Kind.UNKNOWN, Route.parse(null).kind());
        assertEquals(Route.Kind.UNKNOWN, Route.parse("").kind());
        assertEquals(Route.Kind.UNKNOWN, Route.parse("   ").kind());
    }

    @Test public void dialogNameIsEmptyForNonDialogRoutes() {
        assertEquals("", Route.parse("systemux://library").dialogName());
    }

    @Test public void rawIsPreservedUntouched() {
        String in = "  systemux://Settings/wifi?x=1  ";
        assertTrue(Route.parse(in).raw().equals(in));
    }
}
