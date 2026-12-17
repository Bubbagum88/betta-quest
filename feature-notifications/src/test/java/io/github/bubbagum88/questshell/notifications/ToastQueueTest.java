package io.github.bubbagum88.questshell.notifications;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import io.github.bubbagum88.questshell.notifications.ToastQueue.Result;
import io.github.bubbagum88.questshell.notifications.ToastQueue.Slot;

import org.junit.Test;

public class ToastQueueTest {
    static Note normal(String key, long time) { return n(key, null, 4, -1f, time); }
    static Note safety(String key, long time) { return n(key, "err", 4, -1f, time); }
    static Note critical(String key, long time) { return n(key, "sys", 4, -1f, time); }
    static Note call(String key, long time) { return n(key, "call", 4, -1f, time); }
    static Note progress(String key, long time) { return n(key, null, 4, 0.5f, time); }

    static Note n(String key, String category, int importance, float progress, long time) {
        return new Note(key, "p", "P", key, "", category, null, importance, time, true,
                key, false, false, progress);
    }

    @Test
    public void normalShowsOnlyWhenBothSlotsAreEmptyAndDrainsInOrder() {
        ToastQueue q = new ToastQueue();
        Result a = q.offer(normal("a", 1));
        assertEquals(Slot.PRIMARY, a.slot);
        assertTrue(q.offer(normal("b", 2)).queued());
        assertTrue(q.offer(normal("c", 3)).queued());
        assertNull(q.overflow());
        assertTrue(q.remove("a"));
        assertEquals("b", q.drain().shown.key);
        assertTrue(q.remove("b"));
        assertEquals("c", q.drain().shown.key);
        assertTrue(q.remove("c"));
        assertNull(q.drain());
    }

    @Test
    public void safetyClosesANormalPrimaryThenTakesOverflowThenWaits() {
        ToastQueue q = new ToastQueue();
        q.offer(normal("a", 1));
        Result s1 = q.offer(safety("s1", 2));
        assertEquals(Slot.PRIMARY, s1.slot);
        assertEquals("a", s1.closed.key);
        assertEquals(Slot.OVERFLOW, q.offer(safety("s2", 3)).slot);
        assertTrue(q.offer(safety("s3", 4)).queued());
        assertEquals(1, q.waiting());
    }

    @Test
    public void criticalReplacesOnlyANormalOverflowAndQueuesBehindSafety() {
        ToastQueue q = new ToastQueue();
        q.offer(safety("s1", 1));
        q.offer(safety("s2", 2));
        q.offer(safety("s3", 3));              // waits
        assertTrue(q.offer(critical("c1", 4)).queued());   // a safety line exists
        q.remove("s1");
        assertEquals("s3", q.drain().shown.key);           // safety line first
        q.remove("s3");
        assertEquals("c1", q.drain().shown.key);
    }

    @Test
    public void normalWaitsBehindAnyWaitingLine() {
        ToastQueue q = new ToastQueue();
        q.offer(safety("s1", 1));
        q.offer(safety("s2", 2));
        q.offer(safety("s3", 3));
        q.remove("s1");
        q.remove("s2");
        // Both slots free but a safety toast still waits: normal goes behind it.
        assertTrue(q.offer(normal("a", 4)).queued());
        assertEquals("s3", q.drain().shown.key);
    }

    @Test
    public void callClosesANonCallSlotThenTheCallBeforeProgress() {
        ToastQueue q = new ToastQueue();
        q.offer(safety("s", 1));
        Result c1 = q.offer(call("c1", 2));
        assertEquals(Slot.PRIMARY, c1.slot);
        assertEquals("s", c1.closed.key);
        assertEquals(Slot.OVERFLOW, q.offer(progress("p", 3)).slot);
        Result c2 = q.offer(call("c2", 4));
        assertEquals(Slot.PRIMARY, c2.slot);   // the call goes before the progress bar
        assertEquals("c1", c2.closed.key);
    }

    @Test
    public void progressUpdatesAnExistingProgressToastInPlace() {
        ToastQueue q = new ToastQueue();
        q.offer(call("c", 1));
        q.offer(progress("p1", 2));
        assertEquals(Slot.OVERFLOW, q.slotOf("p1"));
        Result p2 = q.offer(progress("p2", 3));
        assertEquals(Slot.OVERFLOW, p2.slot);
        assertEquals("p1", p2.closed.key);
    }

    @Test
    public void progressBetweenTwoCallsTakesTheOverflow() {
        ToastQueue q = new ToastQueue();
        q.offer(call("c1", 1));
        q.offer(call("c2", 2));
        Result p = q.offer(progress("p", 3));
        assertEquals(Slot.OVERFLOW, p.slot);
        assertEquals("c2", p.closed.key);
    }

    @Test
    public void updatesStayWhereTheyAre() {
        ToastQueue q = new ToastQueue();
        q.offer(normal("a", 1));
        q.offer(normal("b", 2));
        Note a2 = normal("a", 5);
        Result r = q.offer(a2);
        assertTrue(r.updated);
        assertSame(a2, q.primary());
        assertTrue(q.offer(normal("b", 6)).queued());
        assertEquals(1, q.waiting());           // replaced in its line, not added twice
        assertFalse(q.remove("zzz"));
        assertTrue(q.contains("b"));
    }
}
