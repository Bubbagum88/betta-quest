package io.github.bubbagum88.questshell.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * All of Betta's Android-backed settings as one plain text file, for
 * export and import (gap list row 11). One line per setting,
 * {@code table/key=value}, lines starting with {@code #} are comments.
 * Pure Java. Import trusts nothing in the file: every line must name a key
 * on {@link AndroidSettings}' list with a value that key accepts, so a file
 * from anywhere can only set what Settings itself may set.
 *
 * <p>{@code global/adb_enabled} is left out of both directions: an imported
 * file must not be able to switch USB debugging off (or on) on its own.
 */
public final class SettingsFile {
    private SettingsFile() {}

    public static final String HEADER = "# Betta settings (one table/key=value per line)";

    /** What an import found: lines to apply, in file order, and lines refused with a reason. */
    public static final class Parsed {
        public final Map<String, String> accepted = new LinkedHashMap<>();
        public final List<String> rejected = new ArrayList<>();
    }

    /** True for a key that is exported and may be imported. */
    public static boolean portable(AndroidSettings.Key key) {
        return !(key.table.equals("global") && key.name.equals("adb_enabled"));
    }

    /** The keys to read for an export, in file order. */
    public static List<AndroidSettings.Key> keys() {
        List<AndroidSettings.Key> out = new ArrayList<>();
        for (AndroidSettings.Key key : AndroidSettings.all()) if (portable(key)) out.add(key);
        return out;
    }

    /** The file text for these values ({@code table/key} to value); unset (null) values are skipped. */
    public static String write(Map<String, String> values) {
        StringBuilder out = new StringBuilder(HEADER).append('\n');
        for (AndroidSettings.Key key : keys()) {
            String value = values.get(key.table + "/" + key.name);
            if (value != null) out.append(key.table).append('/').append(key.name).append('=').append(value).append('\n');
        }
        return out.toString();
    }

    /** Reads a file's text; never throws on bad lines. */
    public static Parsed parse(String text) {
        Parsed result = new Parsed();
        if (text == null) return result;
        for (String raw : text.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            int eq = line.indexOf('=');
            int slash = line.indexOf('/');
            if (eq < 0 || slash < 0 || slash > eq) { result.rejected.add(line + ": not table/key=value"); continue; }
            String table = line.substring(0, slash).trim();
            String name = line.substring(slash + 1, eq).trim();
            String value = line.substring(eq + 1).trim();
            AndroidSettings.Key key = AndroidSettings.find(table, name);
            if (key == null || !portable(key)) { result.rejected.add(line + ": setting not allowed"); continue; }
            String why = AndroidSettings.check(table, name, value);
            if (why != null) { result.rejected.add(line + ": " + why); continue; }
            result.accepted.put(table + "/" + name, value);
        }
        return result;
    }

    /** The helper lines that apply an import. */
    public static List<String> putCommands(Parsed parsed) {
        List<String> lines = new ArrayList<>();
        for (Map.Entry<String, String> e : parsed.accepted.entrySet()) {
            int slash = e.getKey().indexOf('/');
            lines.add(AndroidSettings.putCommand(e.getKey().substring(0, slash), e.getKey().substring(slash + 1), e.getValue()));
        }
        return lines;
    }
}
