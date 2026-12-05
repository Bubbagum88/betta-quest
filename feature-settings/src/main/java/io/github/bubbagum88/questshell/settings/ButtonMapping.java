package io.github.bubbagum88.questshell.settings;

import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

/**
 * Touch controller button remapping (spec 21), pure Java. Twelve buttons,
 * numbered as Meta's preference store numbers them. The first ten can stand
 * in for each other, the two stick clicks only for each other. Stored as
 * {@code controller_key_mapping} = a JSON object from button number to
 * button number; a button missing from it does its own job.
 */
final class ButtonMapping {
    static final String KEY = "controller_key_mapping";
    static final String MODE_KEY = "controller_key_mapping_mode";

    static final String[] NAMES = {
            "A", "B", "X", "Y", "Left trigger", "Right trigger", "Left grip", "Right grip",
            "Menu", "Oculus", "Left stick click", "Right stick click"};
    static final int COUNT = NAMES.length;
    static final int LEFT_TRIGGER = 4, RIGHT_TRIGGER = 5;
    private static final int FIRST_STICK = 10;
    /** Left controller's buttons, then the right's, as the screen lists them. */
    static final int[] LEFT = {2, 3, 4, 6, 8, 10};
    static final int[] RIGHT = {0, 1, 5, 7, 9, 11};

    private static final Pattern PAIR = Pattern.compile("\"?(\\d+)\"?\\s*:\\s*\"?(\\d+)\"?");

    private final int[] target = new int[COUNT];

    ButtonMapping() {
        reset();
    }

    void reset() {
        for (int i = 0; i < COUNT; i++) target[i] = i;
    }

    int target(int button) { return target[button]; }

    /** True when {@code button} may do {@code job}'s job (the fixed table). */
    static boolean allowed(int button, int job) {
        if (button < 0 || button >= COUNT || job < 0 || job >= COUNT) return false;
        return (button >= FIRST_STICK) == (job >= FIRST_STICK);
    }

    /** The jobs {@code button} can be given. */
    static int[] choices(int button) {
        return IntStream.range(0, COUNT).filter(j -> allowed(button, j)).toArray();
    }

    void set(int button, int job) {
        if (!allowed(button, job)) throw new IllegalArgumentException(button + " -> " + job);
        target[button] = job;
    }

    /** Null when it may be saved, else why not: a mapping with no trigger left is refused. */
    String problem() {
        for (int job : target) if (job == LEFT_TRIGGER || job == RIGHT_TRIGGER) return null;
        return "No button would be a trigger. Give a trigger's job to at least one button.";
    }

    boolean isDefault() {
        for (int i = 0; i < COUNT; i++) if (target[i] != i) return false;
        return true;
    }

    /** {"0":1,"1":0} for the buttons that don't do their own job; {} for none. */
    String toJson() {
        StringBuilder json = new StringBuilder("{");
        for (int i = 0; i < COUNT; i++) {
            if (target[i] == i) continue;
            if (json.length() > 1) json.append(',');
            json.append('"').append(i).append("\":").append(target[i]);
        }
        return json.append('}').toString();
    }

    /**
     * Reads a stored mapping. Anything that isn't a number-to-number pair in
     * range and allowed is skipped (the button keeps its own job).
     */
    static ButtonMapping parse(String json) {
        ButtonMapping mapping = new ButtonMapping();
        if (json == null) return mapping;
        Map<Integer, Integer> pairs = new TreeMap<>();
        Matcher m = PAIR.matcher(json);
        while (m.find()) {
            try {
                pairs.put(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
            } catch (NumberFormatException ignored) {
                // too long to be a button number
            }
        }
        for (Map.Entry<Integer, Integer> e : pairs.entrySet()) {
            if (allowed(e.getKey(), e.getValue())) mapping.target[e.getKey()] = e.getValue();
        }
        return mapping;
    }
}
