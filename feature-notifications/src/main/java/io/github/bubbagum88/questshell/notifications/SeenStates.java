package io.github.bubbagum88.questshell.notifications;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * How far the user has got with each notification, as SystemUX v50 tracks it
 * (seen-state enum and tracker, feed view, scroll listener and feed adapter,
 * read in the decomp):
 *
 * <ul>
 * <li>States only move forward: unseen, seen but unread, seen and read,
 *     clicked, dismissed.</li>
 * <li>Opening the feed marks the top five rows seen and read, and every other
 *     unseen row seen but unread.</li>
 * <li>Clicking a row marks it clicked; clicked rows are drawn selected.</li>
 * <li>A removed notification is forgotten.</li>
 * <li>The bar's badge counts listed notifications still unseen (stock also
 *     leaves out Messenger and non-persisted ones, which Betta doesn't have).</li>
 * </ul>
 *
 * Main thread only, like {@link NotificationHub}.
 */
public final class SeenStates {
    public enum State { UNSEEN_AND_UNREAD, SEEN_BUT_UNREAD, SEEN_AND_READ, CLICKED, DISMISSED }

    /** Stock marks this many top rows read when the feed opens. */
    public static final int READ_ON_OPEN = 5;

    private final Map<String, State> states = new HashMap<>();

    /** Moves {@code key} to {@code state} unless it is already further on. */
    public void set(String key, State state) {
        State now = states.get(key);
        if (now == null || state.ordinal() >= now.ordinal()) states.put(key, state);
    }

    /** The state, or UNSEEN_AND_UNREAD when none was recorded. */
    public State get(String key) {
        State s = states.get(key);
        return s == null ? State.UNSEEN_AND_UNREAD : s;
    }

    public void remove(String key) { states.remove(key); }

    /** The feed opened with these row keys, top first. */
    public void feedOpened(List<String> keysTopFirst) {
        for (int i = 0; i < keysTopFirst.size(); i++) {
            set(keysTopFirst.get(i), i < READ_ON_OPEN ? State.SEEN_AND_READ : State.SEEN_BUT_UNREAD);
        }
    }

    /** How many of {@code notes} are listed and still unseen (the badge). */
    public int unseen(List<Note> notes) {
        int count = 0;
        for (Note n : notes) {
            if (NotificationRules.listed(n) && get(n.key) == State.UNSEEN_AND_UNREAD) count++;
        }
        return count;
    }
}
