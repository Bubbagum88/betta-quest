package io.github.bubbagum88.questshell.service.alerts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FanDebounceTest {
    @Test public void faultCountsOnTheThirdReading() {
        FanDebounce f = new FanDebounce();
        assertNull(f.update(true));
        assertNull(f.update(true));
        FanDebounce.Report r = f.update(true);
        assertNotNull(r);
        assertTrue(r.malfunctioning);
        assertEquals(1, r.warnCount);
        assertNull(f.update(true));
    }

    @Test public void recoveryAnnouncedAndRetriesReset() {
        FanDebounce f = new FanDebounce();
        f.update(true); f.update(true); f.update(true);
        FanDebounce.Report ok = f.update(false);
        assertFalse(ok.malfunctioning);
        assertEquals(1, ok.warnCount);
        assertNull(f.update(true));
        assertNull(f.update(true));
        assertEquals(2, f.update(true).warnCount);
    }

    @Test public void normalWhileNormalKeepsRetries() {
        // As stock: a normal reading while already normal returns before the reset.
        FanDebounce f = new FanDebounce();
        assertNull(f.update(true));
        assertNull(f.update(false));
        assertNull(f.update(true));
        assertNotNull(f.update(true));
    }
}
