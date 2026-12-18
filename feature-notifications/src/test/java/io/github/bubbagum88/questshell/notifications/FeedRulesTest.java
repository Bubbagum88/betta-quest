package io.github.bubbagum88.questshell.notifications;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TimeZone;

/** Expected values follow stock SystemUX 455910822's feed rules, written out by hand. */
public class FeedRulesTest {
    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");
    private static final long DAY = 86_400_000L;
    // 2026-12-16 12:00 UTC
    private static final long NOON = 1797422400000L;

    private static Note note(String key, String pkg, long time) {
        return new Note(key, pkg, pkg, "t " + key, "", null, null, 3, time, true);
    }

    private static Note grouped(String key, String pkg, long time, String group, boolean summary) {
        return new Note(key, pkg, pkg, "t " + key, "", null, null, 3, time, true, group, true, summary, -1f);
    }

    @Test public void timeAgoSteps() {
        assertEquals("now", FeedRules.timeAgo(NOON, NOON - 59_000, UTC));
        assertEquals("1m", FeedRules.timeAgo(NOON, NOON - 60_000, UTC));
        assertEquals("59m", FeedRules.timeAgo(NOON, NOON - 3_599_000, UTC));
        assertEquals("1h", FeedRules.timeAgo(NOON, NOON - 3_600_000, UTC));
        assertEquals("Yesterday", FeedRules.timeAgo(NOON, NOON - DAY, UTC));
        assertEquals("2d", FeedRules.timeAgo(NOON, NOON - 2 * DAY, UTC));
        assertEquals("1w", FeedRules.timeAgo(NOON, NOON - 7 * DAY, UTC));
        assertEquals("4w", FeedRules.timeAgo(NOON, NOON - 29 * DAY, UTC));
        assertEquals("1mo", FeedRules.timeAgo(NOON, NOON - 30 * DAY, UTC));
        assertEquals("Dec 16, 2025", FeedRules.timeAgo(NOON, NOON - 365 * DAY, UTC));
    }

    @Test public void feedKeepsNewest48() {
        List<Note> notes = new ArrayList<>();
        for (int i = 0; i < 50; i++) notes.add(note("k" + i, "p" + i, NOON + i));
        List<Note> kept = FeedRules.kept(notes);
        assertEquals(48, kept.size());
        assertEquals("k49", kept.get(0).key);
        assertEquals(Arrays.asList("k1", "k0"), keys(FeedRules.overflow(notes)));
    }

    @Test public void oneUngroupedNotificationStaysAlone() {
        List<FeedRules.Entry> feed = FeedRules.feed(Arrays.asList(note("a", "app", NOON), note("b", "other", NOON - 1)), null, UTC);
        assertEquals(2, feed.size());
        assertFalse(feed.get(0).isGroup());
    }

    @Test public void twoFromOneAppSameDayAutoGroupNewestOnTop() {
        List<FeedRules.Entry> feed = FeedRules.feed(Arrays.asList(
                note("a", "app", NOON - 1000), note("b", "app", NOON), note("c", "app", NOON - DAY)), null, UTC);
        assertEquals(2, feed.size());
        assertEquals("b", feed.get(0).parent.key);
        assertEquals(Arrays.asList("a"), keys(feed.get(0).children));
        assertEquals("c", feed.get(1).parent.key);   // the day before: its own row
    }

    @Test public void progressNotificationsAreNotAutoGrouped() {
        Note downloading = new Note("d", "app", "app", "t", "", null, null, 3, NOON, true, "d", false, false, 0.5f);
        List<FeedRules.Entry> feed = FeedRules.feed(Arrays.asList(downloading, note("a", "app", NOON - 1)), null, UTC);
        assertEquals(2, feed.size());
    }

    @Test public void appGroupSummaryIsTheParent() {
        List<FeedRules.Entry> feed = FeedRules.feed(Arrays.asList(
                grouped("c1", "chat", NOON, "g", false),
                grouped("s", "chat", NOON - 5000, "g", true),
                grouped("c2", "chat", NOON - 1000, "g", false)), null, UTC);
        assertEquals(1, feed.size());
        assertEquals("s", feed.get(0).parent.key);
        assertEquals(Arrays.asList("c1", "c2"), keys(feed.get(0).children));
        assertTrue(feed.get(0).isGroup());
    }

    @Test public void filterToOneApp() {
        List<FeedRules.Entry> feed = FeedRules.feed(Arrays.asList(note("a", "app", NOON), note("b", "other", NOON)), "other", UTC);
        assertEquals(1, feed.size());
        assertEquals("b", feed.get(0).parent.key);
    }

    private static List<String> keys(List<Note> notes) {
        List<String> out = new ArrayList<>();
        for (Note n : notes) out.add(n.key);
        return out;
    }
}
