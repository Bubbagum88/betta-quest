package io.github.bubbagum88.questshell.notifications;

import static org.junit.Assert.assertEquals;

import io.github.bubbagum88.questshell.notifications.ToastRules.Lane;

import org.junit.Test;

public class ToastRulesTest {
    static Note named(String category, String duration) {
        return new Note("k", "p", "P", "t", "", category, null, 4, 1, true, "k", false, false, -1f, duration);
    }

    @Test
    public void lanesInStockOrder() {
        assertEquals(Lane.CALLING, ToastRules.lane(named("call", null)));
        assertEquals(Lane.SAFETY, ToastRules.lane(named("err", null)));
        assertEquals(Lane.SAFETY, ToastRules.lane(named("alarm", null)));
        assertEquals(Lane.CRITICAL, ToastRules.lane(named("sys", null)));
        assertEquals(Lane.CRITICAL, ToastRules.lane(new Note("k", "p", "P", "t", "", null, null, 5, 1, true)));
        assertEquals(Lane.PROGRESS, ToastRules.lane(ToastQueueTest.progress("k", 1)));
        assertEquals(Lane.NORMAL, ToastRules.lane(named(null, null)));
    }

    @Test
    public void namedLengths() {
        assertEquals(5000, ToastRules.durationMs(named(null, null)));
        assertEquals(3000, ToastRules.durationMs(named(null, "short")));
        assertEquals(7000, ToastRules.durationMs(named(null, "LONG")));
        assertEquals(15000, ToastRules.durationMs(named(null, "extended")));
        assertEquals(5000, ToastRules.durationMs(named(null, "indefinite")));
        assertEquals(5000, ToastRules.durationMs(named(null, "forever")));
        assertEquals(30000, ToastRules.durationMs(named("call", null)));
        assertEquals(3000, ToastRules.durationMs(named("call", "SHORT")));
    }

    @Test
    public void hoverTimeIsNotGivenBack() {
        Note n = named(null, null);
        assertEquals(2000, ToastRules.remainingMs(n, 1000, 4000));
        assertEquals(-1000, ToastRules.remainingMs(n, 1000, 7000));
    }
}
