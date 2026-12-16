package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

import org.junit.Test;

/**
 * r730 crash (Betta Home on Lineage, app uid 10120): registerProcessObserver threw
 * SecurityException (needs SET_ACTIVITY_WATCHER) out of DockBar.onShow on the main
 * thread. ForegroundApp's binder calls go through SafeCall, which hands back what
 * they threw and never throws.
 */
public class SafeCallTest {
    @Test public void securityExceptionIsReturnedNotThrown() {
        SecurityException denied = new SecurityException(
                "Permission Denial: registerProcessObserver() requires android.permission.SET_ACTIVITY_WATCHER");
        assertSame(denied, SafeCall.tryCall(() -> { throw denied; }));
    }

    @Test public void successReturnsNull() {
        assertNull(SafeCall.tryCall(() -> { }));
    }
}
