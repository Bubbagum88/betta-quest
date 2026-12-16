package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

import org.junit.Test;

/**
 * r730 crash (Betta Home on Lineage, app uid 10120): registerProcessObserver threw
 * SecurityException (needs SET_ACTIVITY_WATCHER) out of DockBar.onShow on the main
 * thread. ForegroundApp's binder calls must hand back what they threw, never throw.
 */
public class ForegroundAppTest {
    @Test public void securityExceptionIsReturnedNotThrown() {
        SecurityException denied = new SecurityException(
                "Permission Denial: registerProcessObserver() requires android.permission.SET_ACTIVITY_WATCHER");
        assertSame(denied, ForegroundApp.tryCall(() -> { throw denied; }));
    }

    @Test public void successReturnsNull() {
        assertNull(ForegroundApp.tryCall(() -> { }));
    }
}
