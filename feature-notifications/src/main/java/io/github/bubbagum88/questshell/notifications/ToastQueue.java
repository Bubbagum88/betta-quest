package io.github.bubbagum88.questshell.notifications;

import java.util.ArrayList;
import java.util.List;

/**
 * One toast slot and a queue (spec 13, our changes): a new toast takes the
 * slot when it is free, else waits; the next one is the best ranked
 * ({@link NotificationRules#rank}), oldest first among equals.
 */
public final class ToastQueue {
    private Note current;
    private final List<Note> waiting = new ArrayList<>();

    public Note current() { return current; }

    public int waiting() { return waiting.size(); }

    /** True when the toast for {@code key} is shown or waiting. */
    public boolean contains(String key) {
        if (current != null && current.key.equals(key)) return true;
        for (Note n : waiting) if (n.key.equals(key)) return true;
        return false;
    }

    /** Adds a toast. True when it took the empty slot (start its timer). */
    public boolean offer(Note note) {
        if (current != null && current.key.equals(note.key)) {
            current = note;
            return false;
        }
        for (int i = 0; i < waiting.size(); i++) {
            if (waiting.get(i).key.equals(note.key)) {
                waiting.set(i, note);
                return false;
            }
        }
        if (current == null) {
            current = note;
            return true;
        }
        waiting.add(note);
        return false;
    }

    /** The shown toast's time is up: the next one takes the slot (null if none). */
    public Note advance() {
        current = null;
        int best = -1;
        for (int i = 0; i < waiting.size(); i++) {
            if (best < 0 || NotificationRules.rank(waiting.get(i)) < NotificationRules.rank(waiting.get(best))) best = i;
        }
        if (best >= 0) current = waiting.remove(best);
        return current;
    }

    /** The notification was removed: drop its toast. True when it was the shown one. */
    public boolean remove(String key) {
        waiting.removeIf(n -> n.key.equals(key));
        if (current != null && current.key.equals(key)) {
            current = null;
            return true;
        }
        return false;
    }

    public void clear() {
        current = null;
        waiting.clear();
    }
}
