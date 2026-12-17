package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AppWindowRulesTest {
    @Test public void heightWrapsTheRows() {
        assertEquals(16 + 48, AppWindowRules.heightDp(1));
        assertEquals(16 + 3 * 48, AppWindowRules.heightDp(3));
    }

    @Test public void noRowsIsJustThePadding() {
        assertEquals(16, AppWindowRules.heightDp(0));
        assertEquals(16, AppWindowRules.heightDp(-2));
    }

    @Test public void tapRestoresAHiddenWindowAndHidesAShownOne() {
        assertFalse(AppWindowRules.tapMinimises(true));
        assertTrue(AppWindowRules.tapMinimises(false));
    }
}
