package io.github.bubbagum88.questshell.settings;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One QuestEnhancer tweak shown as a Settings section: its check command and
 * its controls, from QuestEnhancer's own catalog (assets/qe-tweaks.json, the
 * same file QE's manager reads, so both apps stay in step). Pure Java; the
 * JSON is read by {@link TweakCatalog}.
 */
final class Tweak {
    /** One control: "header", "switch", "choice" or "button". */
    static final class Control {
        String type = "";
        String label = "";
        String hint = "";
        String on = "";
        String off = "";
        String run = "";
        String confirm = "";
        String confirmOn = "";
        String confirmOff = "";
        String preference = "";
        Pattern state;
        final List<String[]> options = new ArrayList<>();   // {label, value}

        /** True when the check's output says a switch is on. */
        boolean isOn(String output) {
            return state != null && output != null && state.matcher(output).find();
        }

        /** The value a choice shows as chosen, or null. */
        String current(String output) {
            if (state == null || output == null) return null;
            Matcher m = state.matcher(output);
            return m.find() && m.groupCount() >= 1 ? m.group(1) : null;
        }

        /** The choice's command for {@code value}. */
        String command(String value) {
            return run.replace("{value}", value);
        }

        /** Index of the option the output shows, or -1. */
        int chosen(String output) {
            String now = current(output);
            if (now == null) return -1;
            for (int i = 0; i < options.size(); i++) {
                if (options.get(i)[1].equalsIgnoreCase(now)) return i;
            }
            return -1;
        }
    }

    String id = "";
    String name = "";
    String area = "";
    String summary = "";
    String author = "";
    String licence = "";
    String risk = "";
    String check = "";
    String install = "";
    String after = "";
    final List<Control> controls = new ArrayList<>();

    /** A state regex as QE reads it: multi-line, so ^ and $ match each line. */
    static Pattern pattern(String regex) {
        return regex == null || regex.isEmpty() ? null : Pattern.compile(regex, Pattern.MULTILINE);
    }

    /**
     * Tweaks Settings already has its own section for (Status LED, Backlight,
     * Wireless adb, Controllers), and QE's own switches, which live in QE's
     * preferences where only QE's hooks read them.
     */
    static final Set<String> SKIPPED = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "status-led", "backlight", "adb-port", "pair-controllers", "qe-hooks", "qe-cleanup")));

    /** QE's catalog areas on spec 08's pages. */
    private static final Map<String, String> PAGE_OF_AREA = new HashMap<>();
    static {
        PAGE_OF_AREA.put("Updates", "system");
        PAGE_OF_AREA.put("System fixes", "system");
        PAGE_OF_AREA.put("QuestEnhancer", "system");
        PAGE_OF_AREA.put("LED", "customization");
        PAGE_OF_AREA.put("Library", "customization");
        PAGE_OF_AREA.put("Passthrough", "display");
        PAGE_OF_AREA.put("Display", "display");
        PAGE_OF_AREA.put("Casting", "network");
        PAGE_OF_AREA.put("Streaming", "network");
        PAGE_OF_AREA.put("Controllers", "controllers");
    }

    /** The Settings page a tweak goes on; an unknown area goes on System. */
    String page() {
        String page = PAGE_OF_AREA.get(area);
        return page == null ? "system" : page;
    }

    /**
     * The check, wrapped so it always succeeds and its own exit code is the
     * last line: QE's checks exit 3 for "not installed".
     */
    String wrappedCheck() {
        return "( " + check + " ) 2>&1; echo \"__exit=$?\"";
    }

    /** The check's exit code from {@link #wrappedCheck()}'s output, or -1. */
    static int exitCode(String output) {
        Matcher m = Pattern.compile("^__exit=(\\d+)$", Pattern.MULTILINE).matcher(output == null ? "" : output);
        int code = -1;
        while (m.find()) code = Integer.parseInt(m.group(1));
        return code;
    }

    /** The check's own output, without the exit line. */
    static String checkOutput(String output) {
        return output == null ? "" : output.replaceAll("(?m)^__exit=\\d+\\n?", "").trim();
    }
}
