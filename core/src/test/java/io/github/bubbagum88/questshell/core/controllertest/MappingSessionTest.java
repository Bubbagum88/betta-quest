package io.github.bubbagum88.questshell.core.controllertest;

import static org.junit.Assert.*;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.junit.Test;

public class MappingSessionTest {
    static TrackState sample(long ns, int lb, int rb, float rt, float rg) {
        TrackState s = new TrackState();
        s.updateNs = ns;
        s.hand[0].connected = s.hand[1].connected = true;
        s.hand[0].buttons = lb;
        s.hand[1].buttons = rb;
        s.hand[1].trigger = rt;
        s.hand[1].grip = rg;
        return s;
    }

    @Test public void recordsUnionOfBitsWhileDownAndFinishesOnRelease() {
        MappingSession m = new MappingSession("right trigger", "A");
        assertFalse(m.feed(sample(1, 0, 0, 0, 0)));
        assertFalse(m.feed(sample(2, 0, 0x1, 0.07f, 0)));      // touch
        assertFalse(m.feed(sample(3, 0, 0x1 | 0x8, 0.9f, 0))); // click adds a bit
        assertTrue(m.feed(sample(4, 0, 0, 0, 0)));             // released
        MappingSession.Step st = m.steps().get(0);
        assertEquals(0x9, st.bits[1]);
        assertEquals(0, st.bits[0]);
        assertEquals(0.9f, st.peakTrigger[1], 1e-6);
        assertEquals(1, m.index());
    }

    @Test public void aControlHeldFromBeforeTheStepIsNotRecorded() {
        MappingSession m = new MappingSession("A");
        m.feed(sample(1, 0, 0x40, 0, 0));          // still held from last step
        assertFalse(m.steps().get(0).seen);
        m.feed(sample(2, 0, 0, 0, 0));              // released: now armed
        m.feed(sample(3, 0, 0x80, 0, 0));
        assertTrue(m.feed(sample(4, 0, 0, 0, 0)));
        assertEquals(0x80, m.steps().get(0).bits[1]);
    }

    @Test public void deadControlTimesOutAndTheSessionMovesOn() {
        MappingSession m = new MappingSession("X", "Y");
        m.feed(sample(1, 0, 0, 0, 0));
        assertTrue(m.feed(sample(1 + MappingSession.STEP_TIMEOUT_NS, 0, 0, 0, 0)));
        assertTrue(m.steps().get(0).skipped);
        assertEquals(1, m.index());
        assertTrue(m.report().contains("X: nothing seen"));
    }

    @Test public void parsesTheDaemonLayoutAndRejectsTornCopies() {
        byte[] a = new byte[TrackState.SIZE];
        ByteBuffer b = ByteBuffer.wrap(a).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(0, TrackState.MAGIC).putInt(4, 1).putInt(8, 10).putLong(16, 777L);
        int r = 144 + 144;                         // right controller
        b.putInt(r + 8, 1).putInt(r + 12, 0x2000).putFloat(r + 16, 0.5f).putFloat(r + 20, 0.25f)
                .putFloat(r + 24, -1f).putFloat(r + 28, 0.75f);
        TrackState s = TrackState.parse(a, a.clone());
        assertNotNull(s);
        assertEquals(777L, s.updateNs);
        assertTrue(s.hand[1].connected);
        assertFalse(s.hand[0].connected);
        assertEquals(0x2000, s.hand[1].buttons);
        assertEquals(0.5f, s.hand[1].trigger, 0);
        assertEquals(-1f, s.hand[1].stickX, 0);
        byte[] changed = a.clone();
        ByteBuffer.wrap(changed).order(ByteOrder.LITTLE_ENDIAN).putInt(8, 12);
        assertNull(TrackState.parse(a, changed));   // seq moved during the copy
        ByteBuffer.wrap(a).order(ByteOrder.LITTLE_ENDIAN).putInt(8, 11);
        assertNull(TrackState.parse(a, a.clone())); // odd: the daemon is writing
    }
}
