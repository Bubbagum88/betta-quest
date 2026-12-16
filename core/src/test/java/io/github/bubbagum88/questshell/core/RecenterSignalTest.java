package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class RecenterSignalTest {
    @Test public void readsHoldAndSeqAmongOtherLines() {
        RecenterSignal s = RecenterSignal.parse("floor_m 0.00\nrecenter_hold 0.35\nrecenter_seq 4\nlift_m 1.60\n");
        assertEquals(0.35f, s.hold, 1e-6);
        assertEquals(4, s.seq);
    }

    @Test public void missingOrBrokenLinesGiveDefaults() {
        RecenterSignal s = RecenterSignal.parse("recenter_hold abc\nrecenter_seq\n");
        assertEquals(0f, s.hold, 0);
        assertEquals(-1, s.seq);
        assertEquals(0f, RecenterSignal.parse(null).hold, 0);
    }

    @Test public void holdIsClamped() {
        assertEquals(1f, RecenterSignal.parse("recenter_hold 1.7").hold, 0);
        assertEquals(0f, RecenterSignal.parse("recenter_hold -0.2").hold, 0);
    }

    @Test public void completedOnlyWhenSeqGoesUp() {
        RecenterSignal a = RecenterSignal.parse("recenter_seq 4"), b = RecenterSignal.parse("recenter_seq 5");
        assertTrue(RecenterSignal.completed(a, b));
        assertFalse(RecenterSignal.completed(b, b));
        assertFalse(RecenterSignal.completed(null, b));                    // first read: no animation
        assertFalse(RecenterSignal.completed(RecenterSignal.parse(""), b)); // file had no seq before
    }
}
