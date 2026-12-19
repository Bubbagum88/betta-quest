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
        assertEquals(Lane.PROGRESS, ToastRules.lane(new Note("k", "p", "P", "t", "", null, null, 4, 1, true, "k", false, false, 0.5f)));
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

    @Test
    public void clickFallsBackToFirstAction() {
        assertEquals(ToastRules.ClickTarget.CONTENT, ToastRules.clickTarget(true, true));
        assertEquals(ToastRules.ClickTarget.FIRST_ACTION, ToastRules.clickTarget(false, true));
        assertEquals(ToastRules.ClickTarget.NONE, ToastRules.clickTarget(false, false));
    }

    @Test
    public void feedPersistenceOrder() {
        // The extra wins over everything, the VR feed request over the default.
        assertEquals(false, ToastRules.staysInFeed(false, true, true));
        assertEquals(true, ToastRules.staysInFeed(true, false, false));
        assertEquals(false, ToastRules.staysInFeed(null, false, true));
        assertEquals(true, ToastRules.staysInFeed(null, true, false));
        assertEquals(true, ToastRules.staysInFeed(null, null, true));
        assertEquals(false, ToastRules.staysInFeed(null, null, false));
        assertEquals(false, ToastRules.focusOpensFeed(true, false));
        assertEquals(true, ToastRules.focusOpensFeed(true, true));
    }

    @Test
    public void actionCountdowns() {
        assertEquals(-1, ToastRules.countdownMs(null));
        assertEquals(3000, ToastRules.countdownMs("short"));
        assertEquals(15000, ToastRules.countdownMs("EXTENDED"));
        assertEquals(5000, ToastRules.countdownMs("indefinite"));
        assertEquals(5000, ToastRules.countdownMs("soon"));
        assertEquals(0, ToastRules.countdownPercent(5000, 5000));
        assertEquals(40, ToastRules.countdownPercent(5000, 3000));
        assertEquals(100, ToastRules.countdownPercent(5000, 0));
    }
}
