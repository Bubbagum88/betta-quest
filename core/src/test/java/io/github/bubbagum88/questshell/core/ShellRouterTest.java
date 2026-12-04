package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

import org.junit.Test;

public class ShellRouterTest {

    @Test public void aScreenBettaOwnsOpensInBetta() {
        ShellRouter.Decision d = ShellRouter.route("systemux://library");
        assertEquals(ShellRouter.Action.OPEN_SCREEN, d.action());
        assertEquals(ShellDestination.LIBRARY, d.destination());
        assertNull(d.dialog());
    }

    @Test public void underscoreScreenOpensInBetta() {
        ShellRouter.Decision d = ShellRouter.route("systemux://quick_settings");
        assertEquals(ShellRouter.Action.OPEN_SCREEN, d.action());
        assertEquals(ShellDestination.QUICK_SETTINGS, d.destination());
    }

    @Test public void aRecognisedButUnbuiltScreenGoesToMeta() {
        ShellRouter.Decision d = ShellRouter.route("systemux://store");
        assertEquals(ShellRouter.Action.HAND_TO_META, d.action());
        // The destination is still reported so a log can say what was handed off.
        assertEquals(ShellDestination.STORE, d.destination());
    }

    @Test public void anUnknownScreenGoesToMeta() {
        ShellRouter.Decision d = ShellRouter.route("systemux://something_new");
        assertEquals(ShellRouter.Action.HAND_TO_META, d.action());
        assertEquals(ShellDestination.UNKNOWN, d.destination());
    }

    @Test public void aDialogRouteShowsADialog() {
        ShellRouter.Decision d = ShellRouter.route("systemux://dialog/exit");
        assertEquals(ShellRouter.Action.SHOW_DIALOG, d.action());
        assertNotNull(d.dialog());
        assertEquals(SystemDialog.Type.EXIT, d.dialog().type());
    }

    @Test public void aGatingDialogRouteCarriesItsType() {
        ShellRouter.Decision d =
                ShellRouter.route("systemux://dialog/app_launch_blocked_controller_required");
        assertEquals(ShellRouter.Action.SHOW_DIALOG, d.action());
        assertEquals(SystemDialog.Type.CONTROLLER_REQUIRED, d.dialog().type());
    }

    @Test public void aLaunchRouteLaunchesAnApp() {
        ShellRouter.Decision d = ShellRouter.route("vrdesktop://com.example.app/.Main?x=1");
        assertEquals(ShellRouter.Action.LAUNCH_APP, d.action());
        assertEquals("com.example.app", d.route().destination());
        assertEquals(".Main", d.route().path());
    }

    @Test public void aGuardianRouteGoesToMeta() {
        ShellRouter.Decision d = ShellRouter.route("systemux://guardian/adjust");
        assertEquals(ShellRouter.Action.HAND_TO_META, d.action());
    }

    @Test public void emptyAndNullRoutesAreIgnored() {
        assertEquals(ShellRouter.Action.IGNORE, ShellRouter.route("").action());
        assertEquals(ShellRouter.Action.IGNORE, ShellRouter.route("   ").action());
        assertEquals(ShellRouter.Action.IGNORE, ShellRouter.route((String) null).action());
        assertEquals(ShellRouter.Action.IGNORE, ShellRouter.route((Route) null).action());
    }

    @Test public void theBettaSchemeRoutesLikeSystemux() {
        assertEquals(ShellRouter.Action.OPEN_SCREEN, ShellRouter.route("betta://settings").action());
        assertEquals(ShellRouter.Action.SHOW_DIALOG, ShellRouter.route("betta://dialog/exit").action());
    }

    @Test public void theDecisionKeepsTheRouteItCameFrom() {
        Route r = Route.parse("systemux://library");
        ShellRouter.Decision d = ShellRouter.route(r);
        assertSame(r, d.route());
    }
}
