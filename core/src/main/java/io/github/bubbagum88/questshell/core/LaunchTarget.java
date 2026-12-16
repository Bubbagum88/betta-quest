package io.github.bubbagum88.questshell.core;

/**
 * Turns the target of a shell launch broadcast (quest1-DECOMP specs 29, 46)
 * into something the router takes. The target is a {@code systemux://} route
 * (or any URI), a package, or {@code package/class}; the 2D desktop target is
 * dropped.
 */
public final class LaunchTarget {
    public static final String DESKTOP = "com.oculus.vrshell.desktop";
    /** Prefix of a bare package name: the caller still has to find its launcher activity. */
    public static final String PACKAGE = "package:";

    private LaunchTarget() { }

    /** First non-empty of the data, the {@code intent_data} extra and the {@code uri} extra. */
    public static String pick(String data, String intentData, String uri) {
        if (data != null && !data.isEmpty()) return data;
        if (intentData != null && !intentData.isEmpty()) return intentData;
        if (uri != null && !uri.isEmpty()) return uri;
        return null;
    }

    /** A link for the router, {@code package:<name>} for a bare package, or null to ignore. */
    public static String link(String target) {
        if (target == null || target.isEmpty() || DESKTOP.equals(target)) return null;
        if (target.contains("://")) return target;
        if (target.indexOf('/') > 0) return "vrdesktop://" + target;
        if (target.indexOf(' ') >= 0 || target.indexOf('.') < 0) return null;
        return PACKAGE + target;
    }
}
