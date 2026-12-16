package io.github.bubbagum88.questshell.service.applock;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Test;

public class AppLockRulesTest {

    // Stock stores the list comma-joined with no spaces.
    @Test public void listRoundTripsInStocksFormat() {
        List<String> list = Arrays.asList("com.a", "com.b");
        assertEquals("com.a,com.b", AppLockRules.format(list));
        assertEquals(list, AppLockRules.parse("com.a,com.b"));
    }

    @Test public void parseToleratesEmptyBlankAndRepeats() {
        assertEquals(Collections.emptyList(), AppLockRules.parse(""));
        assertEquals(Collections.emptyList(), AppLockRules.parse(null));
        assertEquals(Arrays.asList("com.a", "com.b"), AppLockRules.parse(" com.a,,com.b ,com.a"));
    }

    @Test public void lockingAddsOnceAndUnlockingRemovesOnlyThatApp() {
        List<String> one = AppLockRules.with(Collections.<String>emptyList(), "a", true);
        assertEquals(Arrays.asList("a", "b"), AppLockRules.with(AppLockRules.with(one, "b", true), "a", true));
        assertEquals(Arrays.asList("a", "c"), AppLockRules.with(Arrays.asList("a", "b", "c"), "b", false));
    }

    // Stock turns the master switch on when an app is locked and never off on unlock.
    @Test public void masterSwitchFollowsStock() {
        assertTrue(AppLockRules.enabledAfter(false, true));
        assertFalse(AppLockRules.enabledAfter(false, false));
        assertTrue(AppLockRules.enabledAfter(true, false));
    }

    @Test public void lockedNeedsListSwitchAndDeviceLock() {
        List<String> list = Collections.singletonList("com.a");
        assertTrue(AppLockRules.isLocked(list, true, true, "com.a"));
        assertFalse(AppLockRules.isLocked(list, false, true, "com.a"));   // switch off
        assertFalse(AppLockRules.isLocked(list, true, false, "com.a"));   // no device lock
        assertFalse(AppLockRules.isLocked(list, true, true, "com.b"));    // not listed
    }

    @Test public void schemaDeclaresStocksThreeKeys() {
        String s = AppLockRules.schema();
        assertTrue(s.contains("\"key\":\"vrshell_launch_check_locked_apps\",\"type\":\"string\",\"default\":\"\""));
        assertTrue(s.contains("\"key\":\"vrshell_launch_check_apps_lock_enabled\",\"type\":\"boolean\",\"default\":\"false\""));
        assertTrue(s.contains("\"key\":\"vrshell_launch_check_launch_locked_app\",\"type\":\"string\""));
    }
}
