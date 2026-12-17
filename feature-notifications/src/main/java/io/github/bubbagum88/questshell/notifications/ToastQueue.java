package io.github.bubbagum88.questshell.notifications;

import io.github.bubbagum88.questshell.notifications.ToastRules.Lane;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Two toast slots and three waiting lines, as SystemUX v50's toast
 * controller runs them (behaviour only; see
 * docs/PORT-OVERLAY-NOTIFICATIONS-QS.md):
 *
 * <ul>
 * <li>A toast already in a slot is updated where it is.</li>
 * <li>Safety, critical and normal toasts wait behind any of their own or
 *     better lane already waiting, so the lines keep their order.</li>
 * <li>A normal toast shows only when both slots are empty, else it waits.</li>
 * <li>Safety and critical take an empty slot, or close a worse toast
 *     (primary first), else wait in their own line.</li>
 * <li>Calls always show: in a slot without a call or progress bar, else
 *     over another call, else over the older one. Progress bars always
 *     show: over an existing progress toast, else an empty slot or one
 *     without a call.</li>
 * <li>When a slot empties, one toast is taken from the best non-empty line.</li>
 * </ul>
 *
 * A closed toast is dropped, not queued again (stock). Pure state; the hub
 * runs the timers.
 */
public final class ToastQueue {
    public enum Slot { PRIMARY, OVERFLOW }

    /** What {@link #offer} or {@link #drain} did. */
    public static final class Result {
        /** The note shown or updated; null when it went into a line. */
        public final Note shown;
        public final Slot slot;
        /** The toast it closed to make room, or null. */
        public final Note closed;
        /** It was already in the slot and was updated in place. */
        public final boolean updated;

        Result(Note shown, Slot slot, Note closed, boolean updated) {
            this.shown = shown;
            this.slot = slot;
            this.closed = closed;
            this.updated = updated;
        }

        public boolean queued() { return shown == null; }
    }

    private static final Result QUEUED = new Result(null, null, null, false);

    private Note primary, overflow;
    private final Deque<Note> safety = new ArrayDeque<>();
    private final Deque<Note> critical = new ArrayDeque<>();
    private final Deque<Note> normal = new ArrayDeque<>();

    public Note primary() { return primary; }

    public Note overflow() { return overflow; }

    public int waiting() { return safety.size() + critical.size() + normal.size(); }

    /** True when the toast for {@code key} is shown or waiting. */
    public boolean contains(String key) {
        return slotOf(key) != null || inLine(safety, key) || inLine(critical, key) || inLine(normal, key);
    }

    /** Where {@code key} is shown, or null. */
    public Slot slotOf(String key) {
        if (primary != null && primary.key.equals(key)) return Slot.PRIMARY;
        if (overflow != null && overflow.key.equals(key)) return Slot.OVERFLOW;
        return null;
    }

    /** Adds a toast that passed the user's switches. */
    public Result offer(Note note) {
        Slot at = slotOf(note.key);
        if (at != null) {
            set(at, note);
            return new Result(note, at, null, true);
        }
        // Betta: an update to a toast still waiting replaces it in its line
        // (stock would queue it a second time).
        if (replaceInLine(safety, note) || replaceInLine(critical, note) || replaceInLine(normal, note)) {
            return QUEUED;
        }
        Lane lane = ToastRules.lane(note);
        switch (lane) {
            case SAFETY:
                if (!safety.isEmpty()) return queue(safety, note);
                break;
            case CRITICAL:
                if (!safety.isEmpty() || !critical.isEmpty()) return queue(critical, note);
                break;
            case NORMAL:
                if (waiting() > 0) return queue(normal, note);
                break;
            default:
                break;
        }
        return request(note, lane);
    }

    /** The toast's time is up or it was removed. True when it held a slot. */
    public boolean remove(String key) {
        safety.removeIf(n -> n.key.equals(key));
        critical.removeIf(n -> n.key.equals(key));
        normal.removeIf(n -> n.key.equals(key));
        Slot at = slotOf(key);
        if (at == null) return false;
        set(at, null);
        return true;
    }

    /** A slot emptied: try the next waiting toast. Null when none waits. */
    public Result drain() {
        Note next = !safety.isEmpty() ? safety.poll()
                : !critical.isEmpty() ? critical.poll()
                : normal.poll();
        if (next == null) return null;
        return request(next, ToastRules.lane(next));
    }

    public void clear() {
        primary = overflow = null;
        safety.clear();
        critical.clear();
        normal.clear();
    }

    private Result request(Note note, Lane lane) {
        switch (lane) {
            case SAFETY: return better(note, safety, Lane.SAFETY.rank);
            case CRITICAL: return better(note, critical, Lane.CRITICAL.rank);
            case CALLING: return calling(note);
            case PROGRESS: return progress(note);
            default:
                if (primary == null && overflow == null) return show(note, Slot.PRIMARY);
                return queue(normal, note);
        }
    }

    /** Safety and critical: empty or normal primary, else empty or worse overflow, else wait. */
    private Result better(Note note, Deque<Note> line, int rank) {
        if (primary == null || ToastRules.lane(primary) == Lane.NORMAL) return show(note, Slot.PRIMARY);
        if (overflow == null || ToastRules.lane(overflow).rank > rank) return show(note, Slot.OVERFLOW);
        return queue(line, note);
    }

    private Result calling(Note note) {
        if (primary == null || rank(primary) > Lane.PROGRESS.rank) return show(note, Slot.PRIMARY);
        if (overflow == null || rank(overflow) > Lane.PROGRESS.rank) return show(note, Slot.OVERFLOW);
        return show(note, leastNeeded());
    }

    private Result progress(Note note) {
        if (primary != null && ToastRules.lane(primary) == Lane.PROGRESS) return show(note, Slot.PRIMARY);
        if (overflow != null && ToastRules.lane(overflow) == Lane.PROGRESS) return show(note, Slot.OVERFLOW);
        if (primary == null) return show(note, Slot.PRIMARY);
        if (rank(primary) >= Lane.PROGRESS.rank) return show(note, Slot.PRIMARY);
        // The primary holds a call here, so the overflow slot gives way
        // (stock; its later tie-breaks can't be reached).
        return show(note, Slot.OVERFLOW);
    }

    /**
     * A call when both slots hold calls or progress: it replaces the slot
     * with the lower stock number (a call before a progress bar), the older
     * one on a tie.
     */
    private Slot leastNeeded() {
        int p = rank(primary), o = rank(overflow);
        if (p < o) return Slot.PRIMARY;
        if (o < p) return Slot.OVERFLOW;
        return olderSlot();
    }

    private Slot olderSlot() {
        return primary.postTime <= overflow.postTime ? Slot.PRIMARY : Slot.OVERFLOW;
    }

    private Result show(Note note, Slot slot) {
        Note closed = slot == Slot.PRIMARY ? primary : overflow;
        set(slot, note);
        return new Result(note, slot, closed, false);
    }

    private void set(Slot slot, Note note) {
        if (slot == Slot.PRIMARY) primary = note;
        else overflow = note;
    }

    private static int rank(Note n) { return ToastRules.lane(n).rank; }

    private static Result queue(Deque<Note> line, Note note) {
        line.add(note);
        return QUEUED;
    }

    private static boolean inLine(Deque<Note> line, String key) {
        for (Note n : line) if (n.key.equals(key)) return true;
        return false;
    }

    private static boolean replaceInLine(Deque<Note> line, Note note) {
        Note[] all = line.toArray(new Note[0]);
        for (int i = 0; i < all.length; i++) {
            if (all[i].key.equals(note.key)) {
                all[i] = note;
                line.clear();
                for (Note n : all) line.add(n);
                return true;
            }
        }
        return false;
    }
}
