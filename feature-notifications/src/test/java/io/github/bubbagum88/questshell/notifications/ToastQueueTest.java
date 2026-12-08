package io.github.bubbagum88.questshell.notifications;

import static io.github.bubbagum88.questshell.notifications.NotificationRulesTest.note;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ToastQueueTest {
    @Test
    public void firstTakesTheSlotOthersWaitCallsJumpTheQueue() {
        ToastQueue q = new ToastQueue();
        assertTrue(q.offer(note("a", "p", "A", null, null, 4, 1)));
        assertFalse(q.offer(note("b", "p", "B", null, null, 4, 2)));
        assertFalse(q.offer(note("c", "p", "C", null, "call", 4, 3)));
        assertEquals(2, q.waiting());
        assertEquals("c", q.advance().key);
        assertEquals("b", q.advance().key);
        assertNull(q.advance());
    }

    @Test
    public void updateReplacesAndRemoveDropsTheShownOne() {
        ToastQueue q = new ToastQueue();
        q.offer(note("a", "p", "A", null, null, 4, 1));
        assertFalse(q.offer(note("a", "p", "A2", null, null, 4, 2)));
        assertEquals("A2", q.current().title);
        q.offer(note("b", "p", "B", null, null, 4, 3));
        assertFalse(q.remove("b"));
        assertTrue(q.remove("a"));
        assertNull(q.current());
        assertNull(q.advance());
    }

    @Test
    public void containsShownAndWaiting() {
        ToastQueue q = new ToastQueue();
        q.offer(note("a", "p", "A", null, null, 4, 1));
        q.offer(note("b", "p", "B", null, null, 4, 2));
        assertTrue(q.contains("a"));
        assertTrue(q.contains("b"));
        assertFalse(q.contains("c"));
    }
}
