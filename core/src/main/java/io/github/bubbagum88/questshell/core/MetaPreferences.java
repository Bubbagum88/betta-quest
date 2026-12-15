package io.github.bubbagum88.questshell.core;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Meta's settings and preferences store, read and written with the
 * firmware's {@code oculuspreferences} tool as root (specs 10 and 14). Only
 * builds commands from keys and values the caller names; never runs them.
 */
public final class MetaPreferences {
    private MetaPreferences() {}

    public static final String TOOL = "oculuspreferences";

    /** Reads every key in one call. */
    public static String getCommand(String... keys) {
        StringBuilder command = new StringBuilder(TOOL).append(" --getc");
        for (String key : keys) command.append(' ').append(checked(key));
        return command.toString();
    }

    public static String setCommand(String key, String value) {
        return TOOL + " --setc " + checked(key) + " " + checked(value);
    }

    private static final java.util.regex.Pattern HOME_URI =
            java.util.regex.Pattern.compile("apk://[A-Za-z0-9_.]+/assets/scene\\.zip");

    /** Sets a home URI ({@code apk://<package>/assets/scene.zip}), single-quoted. */
    public static String setUriCommand(String key, String uri) {
        if (uri == null || !HOME_URI.matcher(uri).matches()) {
            throw new IllegalArgumentException("not a home URI: " + uri);
        }
        return TOOL + " --setc " + checked(key) + " '" + uri + "'";
    }

    /**
     * Sets a JSON value made only of numbers, quotes, colons, commas and
     * braces (a button mapping, say), single-quoted for the shell.
     */
    public static String setJsonCommand(String key, String json) {
        if (json == null || !json.matches("[{}0-9\":, ]*")) {
            throw new IllegalArgumentException("not a numbers-only JSON value: " + json);
        }
        return TOOL + " --setc " + checked(key) + " '" + json + "'";
    }

    /** Keys and values are plain words: nothing a shell would read as more. */
    private static String checked(String word) {
        if (word == null || !word.matches("[A-Za-z0-9_.-]+")) {
            throw new IllegalArgumentException("not a plain word: " + word);
        }
        return word;
    }

    private static final Pattern LINE = Pattern.compile("^\\[(\\S+) : (.*)\\] retrieved successfully$");

    /**
     * Reads {@code --getc} output: lines like
     * {@code [telemetry_state : "on"] retrieved successfully}. Quotes around
     * a string value are removed; other lines are skipped.
     */
    public static Map<String, String> parse(String output) {
        Map<String, String> out = new LinkedHashMap<>();
        if (output == null) return out;
        for (String raw : output.split("\n")) {
            Matcher m = LINE.matcher(raw.trim());
            if (!m.matches()) continue;
            String value = m.group(2).trim();
            if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
                value = value.substring(1, value.length() - 1);
            }
            out.put(m.group(1), value);
        }
        return out;
    }
}
