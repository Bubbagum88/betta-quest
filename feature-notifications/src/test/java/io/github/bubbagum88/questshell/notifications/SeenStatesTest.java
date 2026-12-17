package io.github.bubbagum88.questshell.notifications;

import static io.github.bubbagum88.questshell.notifications.NotificationRulesTest.note;
import static org.junit.Assert.assertEquals;

import io.github.bubbagum88.questshell.notifications.SeenStates.State;

import java.util.Arrays;

import org.junit.Test;

public class SeenStatesTest {
    @Test
    public void statesOnlyMoveForward() {
        SeenStates s = new SeenStates();
        assertEquals(State.UNSEEN_AND_UNREAD, s.get("a"));
        s.set("a", State.CLICKED);
        s.set("a", State.SEEN_BUT_UNREAD);
        assertEquals(State.CLICKED, s.get("a"));
        s.remove("a");
        assertEquals(State.UNSEEN_AND_UNREAD, s.get("a"));
    }

    @Test
    public void openingTheFeedReadsTheTopFiveAndSeesTheRest() {
        SeenStates s = new SeenStates();
        s.set("b", State.CLICKED);
        s.feedOpened(Arrays.asList("a", "b", "c", "d", "e", "f", "g"));
        assertEquals(State.SEEN_AND_READ, s.get("a"));
        assertEquals(State.CLICKED, s.get("b"));
        assertEquals(State.SEEN_AND_READ, s.get("e"));
        assertEquals(State.SEEN_BUT_UNREAD, s.get("f"));
    }

    @Test
    public void badgeCountsListedUnseenOnly() {
        SeenStates s = new SeenStates();
        Note a = note("a", "p", "A", null, null, 3, 1);
        Note b = note("b", "p", "B", null, null, 3, 2);
        Note blank = note("c", "p", " ", "", null, 3, 3);
        s.set("b", State.SEEN_BUT_UNREAD);
        assertEquals(1, s.unseen(Arrays.asList(a, b, blank)));
    }
}
