package io.github.bubbagum88.questshell.core.controllertest;

import java.util.ArrayList;
import java.util.List;

/**
 * Walks through the controls one at a time and records which raw bits and
 * values each one produces. No UI, no clock of its own: the caller passes
 * the sample time (the daemon's update_ns), so tests are exact.
 *
 * A step starts once the controllers are at rest (all bits clear, analog
 * values low). It records everything seen while the control is down: the
 * union of button bits per hand, the peak trigger, grip and stick. The step
 * is done when the controllers come back to rest after something was seen.
 * A step with nothing seen after STEP_TIMEOUT_NS is recorded as "nothing"
 * and skipped, so one dead control never blocks the rest.
 */
public final class MappingSession {
    public static final long STEP_TIMEOUT_NS = 20_000_000_000L;
    private static final float DOWN = 0.5f, REST = 0.15f;

    public static final class Step {
        public final String prompt;
        public int[] bits = new int[2];      // union per hand, [0] left [1] right
        public float[] peakTrigger = new float[2], peakGrip = new float[2];
        public float[] peakStickX = new float[2], peakStickY = new float[2];
        public boolean seen, skipped;
        public long startNs, endNs;
        Step(String prompt) { this.prompt = prompt; }
    }

    private final List<Step> steps = new ArrayList<>();
    private int current;
    private boolean armed;       // controllers have been at rest since the step began
    private boolean[] connected = new boolean[2];

    public MappingSession(String... prompts) {
        for (String p : prompts) steps.add(new Step(p));
    }

    /** The prompts isaac asked for, in order. */
    public static MappingSession standard() {
        return new MappingSession(
                "right trigger", "right grip", "A", "B",
                "left trigger", "left grip", "X", "Y",
                "right stick: push it up", "left stick: push it up",
                "right stick: click it", "left stick: click it",
                "menu button (left)", "Oculus button (right)");
    }

    public List<Step> steps() { return steps; }
    public boolean done() { return current >= steps.size(); }
    public Step currentStep() { return done() ? null : steps.get(current); }
    public int index() { return current; }

    static boolean atRest(TrackState s) {
        for (TrackState.Hand h : s.hand)
            if (h.buttons != 0 || h.trigger > REST || h.grip > REST
                    || Math.abs(h.stickX) > REST || Math.abs(h.stickY) > REST) return false;
        return true;
    }

    private static boolean active(TrackState.Hand h) {
        return h.buttons != 0 || h.trigger > DOWN || h.grip > DOWN
                || Math.abs(h.stickX) > DOWN || Math.abs(h.stickY) > DOWN;
    }

    /** Feeds one sample. Returns true when the current step just finished. */
    public boolean feed(TrackState s) {
        if (done() || s == null) return false;
        Step st = steps.get(current);
        for (int i = 0; i < 2; i++) connected[i] = s.hand[i].connected;
        if (st.startNs == 0) st.startNs = s.updateNs;
        boolean rest = atRest(s);
        if (!armed) {            // wait for rest first, so a held control is not recorded
            armed = rest;
            if (!armed) return timeout(st, s);
            return false;
        }
        boolean any = active(s.hand[0]) || active(s.hand[1]);
        if (any) {
            st.seen = true;
            for (int i = 0; i < 2; i++) {
                TrackState.Hand h = s.hand[i];
                st.bits[i] |= h.buttons;
                st.peakTrigger[i] = Math.max(st.peakTrigger[i], h.trigger);
                st.peakGrip[i] = Math.max(st.peakGrip[i], h.grip);
                if (Math.abs(h.stickX) > Math.abs(st.peakStickX[i])) st.peakStickX[i] = h.stickX;
                if (Math.abs(h.stickY) > Math.abs(st.peakStickY[i])) st.peakStickY[i] = h.stickY;
            }
        }
        if (st.seen && rest) return finish(st, s.updateNs);
        return timeout(st, s);
    }

    private boolean timeout(Step st, TrackState s) {
        if (!st.seen && s.updateNs - st.startNs >= STEP_TIMEOUT_NS) {
            st.skipped = true;
            return finish(st, s.updateNs);
        }
        return false;
    }

    private boolean finish(Step st, long ns) {
        st.endNs = ns;
        current++;
        armed = false;
        return true;
    }

    /** Plain text, one line per step; what the PC pulls. */
    public String report() {
        StringBuilder b = new StringBuilder("# Betta controller test: raw bits from /dev/q1track/poses\n");
        b.append("# connected: left=").append(connected[0]).append(" right=").append(connected[1]).append('\n');
        for (Step st : steps) {
            b.append(st.prompt).append(": ");
            if (st.skipped) { b.append("nothing seen\n"); continue; }
            if (!st.seen) { b.append("not reached\n"); continue; }
            b.append(String.format("left bits 0x%x right bits 0x%x", st.bits[0], st.bits[1]));
            b.append(String.format(" | trigger L %.2f R %.2f grip L %.2f R %.2f", st.peakTrigger[0],
                    st.peakTrigger[1], st.peakGrip[0], st.peakGrip[1]));
            b.append(String.format(" | stick L %.2f,%.2f R %.2f,%.2f", st.peakStickX[0], st.peakStickY[0],
                    st.peakStickX[1], st.peakStickY[1]));
            b.append(String.format(" | sample ns %d..%d\n", st.startNs, st.endNs));
        }
        return b.toString();
    }
}
