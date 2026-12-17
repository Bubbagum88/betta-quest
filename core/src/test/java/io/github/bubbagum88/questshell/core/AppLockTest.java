package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class AppLockTest {
    @Test public void lockingAddsOnceAndKeepsOrder() {
        List<String> one = AppLock.with(Collections.<String>emptyList(), "a", true);
        List<String> two = AppLock.with(AppLock.with(one, "b", true), "a", true);
        assertEquals(Arrays.asList("a", "b"), two);
    }

    @Test public void unlockingRemovesOnlyThatApp() {
        assertEquals(Arrays.asList("a", "c"), AppLock.with(Arrays.asList("a", "b", "c"), "b", false));
        assertEquals(Arrays.asList("a"), AppLock.with(Arrays.asList("a"), "zzz", false));
    }

    @Test public void bulkEditLocksEachOnceAndUnlocksOnlyThose() {
        assertEquals(Arrays.asList("a", "b", "c"),
                AppLock.withAll(Arrays.asList("a"), Arrays.asList("b", "a", "c"), true));
        assertEquals(Arrays.asList("b"),
                AppLock.withAll(Arrays.asList("a", "b", "c"), Arrays.asList("a", "c", "x"), false));
    }
}
