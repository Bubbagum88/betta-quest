package io.github.bubbagum88.questshell.service.settingsstore;

import java.util.Locale;

import io.github.bubbagum88.questshell.core.services.Preferences.Type;

/** One declared key, as stock's key info: name, type, default, scope, owner, writable. */
final class PrefKey {
    /** Stock's scopes: 0 system (one value), 1 per user, 2 per user and readable across users. */
    enum Scope { SYSTEM, USER, CROSS_USER }

    final String key;
    final Type type;
    final String defaultValue;
    final Scope scope;
    final String owner;
    /** Stock's "hasWritePermission": packages other than the owner may write. */
    final boolean writable;

    PrefKey(String key, Type type, String defaultValue, Scope scope, String owner, boolean writable) {
        this.key = key;
        this.type = type;
        this.defaultValue = defaultValue;
        this.scope = scope;
        this.owner = owner;
        this.writable = writable;
    }

    /** Stock's schema type names. Null for an unknown name. */
    static Type type(String name) {
        if (name == null) return null;
        switch (name) {
            case "integer": return Type.INTEGER;
            case "double": return Type.DOUBLE;
            case "string": return Type.STRING;
            case "long": return Type.LONG;
            case "boolean": return Type.BOOLEAN;
            case "float": return Type.FLOAT;
            default: return null;
        }
    }

    /** Stock's schema scope names: "system", "crossUser", anything else per user. */
    static Scope scope(String name) {
        if ("system".equals(name)) return Scope.SYSTEM;
        if ("crossUser".equals(name)) return Scope.CROSS_USER;
        return Scope.USER;
    }

    static String typeName(Type t) { return t.name().toLowerCase(Locale.ROOT); }

    static String scopeName(Scope s) {
        return s == Scope.SYSTEM ? "system" : s == Scope.CROSS_USER ? "crossUser" : "user";
    }

    /**
     * A schema default as stock reads it: numbers through C's strtol/strtod,
     * so leading garbage reads as 0 and doubles print with six decimals.
     */
    static String normalizeDefault(Type type, String raw) {
        String s = raw == null ? "" : raw.trim();
        switch (type) {
            case INTEGER: return Integer.toString((int) leadingLong(s));
            case LONG: return Long.toString(leadingLong(s));
            case DOUBLE: return String.format(Locale.ROOT, "%f", leadingDouble(s));
            case FLOAT: return String.format(Locale.ROOT, "%f", (float) leadingDouble(s));
            case BOOLEAN: return Boolean.toString("true".equalsIgnoreCase(s) || "1".equals(s));
            default: return raw == null ? "" : raw;
        }
    }

    /**
     * A written value, strictly (Betta's change: stock's typed setters can't
     * send a malformed number; our text API can, so it is refused). Null when
     * it doesn't read as {@code type}.
     */
    static String normalizeValue(Type type, String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        try {
            switch (type) {
                case INTEGER: return Integer.toString(Integer.parseInt(s));
                case LONG: return Long.toString(Long.parseLong(s));
                case DOUBLE: {
                    double d = Double.parseDouble(s);
                    return Double.isNaN(d) || Double.isInfinite(d) ? null : String.format(Locale.ROOT, "%f", d);
                }
                case FLOAT: {
                    float f = Float.parseFloat(s);
                    return Float.isNaN(f) || Float.isInfinite(f) ? null : String.format(Locale.ROOT, "%f", f);
                }
                case BOOLEAN:
                    if ("true".equalsIgnoreCase(s) || "false".equalsIgnoreCase(s)) return s.toLowerCase(Locale.ROOT);
                    return null;
                default: return raw;
            }
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static long leadingLong(String s) {
        int i = 0, n = s.length();
        boolean neg = false;
        if (i < n && (s.charAt(i) == '-' || s.charAt(i) == '+')) neg = s.charAt(i++) == '-';
        long v = 0;
        while (i < n && Character.isDigit(s.charAt(i))) {
            v = v * 10 + (s.charAt(i++) - '0');
            if (v < 0) return neg ? Long.MIN_VALUE : Long.MAX_VALUE; // strtol clamps
        }
        return neg ? -v : v;
    }

    private static double leadingDouble(String s) {
        for (int end = s.length(); end > 0; end--) {
            try {
                return Double.parseDouble(s.substring(0, end));
            } catch (NumberFormatException ignored) {
                // shorter prefix
            }
        }
        return 0;
    }
}
