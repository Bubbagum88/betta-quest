package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

public class ShellDispatcherTest {

    /** Records every nav call so a test can assert exactly one happened. */
    private static final class RecordingNav implements ShellNav {
        final List<String> calls = new ArrayList<>();
        ShellDestination openedScreen;
        Route openedRoute;
        SystemDialog shownDialog;
        Route launched;
        Route handedToMeta;

        @Override public void openScreen(ShellDestination destination, Route route) {
            calls.add("openScreen");
            openedScreen = destination;
            openedRoute = route;
        }
        @Override public void showDialog(SystemDialog dialog) {
            calls.add("showDialog");
            shownDialog = dialog;
        }
        @Override public void launchApp(Route route) {
            calls.add("launchApp");
            launched = route;
        }
        @Override public void handToMeta(Route route) {
            calls.add("handToMeta");
            handedToMeta = route;
        }
    }

    @Test public void ownedScreenOpensInBetta() {
        RecordingNav nav = new RecordingNav();
        ShellRouter.Action a = new ShellDispatcher(nav).dispatch("systemux://library");
        assertEquals(ShellRouter.Action.OPEN_SCREEN, a);
        assertEquals("[openScreen]", nav.calls.toString());
        assertEquals(ShellDestination.LIBRARY, nav.openedScreen);
        assertEquals("library", nav.openedRoute.destination());
    }

    @Test public void unbuiltScreenIsHandedToMeta() {
        RecordingNav nav = new RecordingNav();
        ShellRouter.Action a = new ShellDispatcher(nav).dispatch("systemux://store");
        assertEquals(ShellRouter.Action.HAND_TO_META, a);
        assertEquals("[handToMeta]", nav.calls.toString());
        assertEquals("store", nav.handedToMeta.destination());
    }

    @Test public void dialogRouteShowsADialog() {
        RecordingNav nav = new RecordingNav();
        new ShellDispatcher(nav).dispatch("systemux://dialog/exit");
        assertEquals("[showDialog]", nav.calls.toString());
        assertEquals(SystemDialog.Type.EXIT, nav.shownDialog.type());
    }

    @Test public void launchRouteLaunchesTheApp() {
        RecordingNav nav = new RecordingNav();
        new ShellDispatcher(nav).dispatch("vrdesktop://com.example.app/.Main");
        assertEquals("[launchApp]", nav.calls.toString());
        assertEquals("com.example.app", nav.launched.destination());
        assertEquals(".Main", nav.launched.path());
    }

    @Test public void guardianRouteIsHandedToMeta() {
        RecordingNav nav = new RecordingNav();
        new ShellDispatcher(nav).dispatch("systemux://guardian/adjust");
        assertEquals("[handToMeta]", nav.calls.toString());
    }

    @Test public void ignoredRouteTouchesNothing() {
        RecordingNav nav = new RecordingNav();
        ShellRouter.Action a = new ShellDispatcher(nav).dispatch("");
        assertEquals(ShellRouter.Action.IGNORE, a);
        assertEquals("[]", nav.calls.toString());
        assertNull(nav.openedScreen);
        assertNull(nav.shownDialog);
        assertNull(nav.launched);
        assertNull(nav.handedToMeta);
    }

    @Test public void dispatchingAPreMadeDecisionActsOnIt() {
        RecordingNav nav = new RecordingNav();
        ShellRouter.Decision d = ShellRouter.route("betta://settings");
        new ShellDispatcher(nav).dispatch(d);
        assertEquals("[openScreen]", nav.calls.toString());
        assertSame(d.route(), nav.openedRoute);
        assertEquals(ShellDestination.SETTINGS, nav.openedScreen);
    }

    @Test public void aNullNavIsRejected() {
        try {
            new ShellDispatcher(null);
            fail("expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            // ok
        }
    }
}
