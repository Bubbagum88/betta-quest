package io.github.bubbagum88.questshell.core;

/**
 * The read-only system properties Betta's About page shows (spec 27), and the
 * helper line that reads one. Only these names are accepted, so no free text
 * reaches {@code getprop}. Pure Java.
 */
public final class SystemProps {
    private SystemProps() {}

    public static final String[][] ABOUT = {
            {"Build", "ro.build.display.id"},
            {"LineageOS", "ro.lineage.version"},
            {"Android", "ro.build.version.release"},
            {"Security patch", "ro.build.version.security_patch"},
            {"Model", "ro.product.model"},
    };

    public static boolean allowed(String name) {
        for (String[] row : ABOUT) if (row[1].equals(name)) return true;
        return false;
    }

    /** {@code prop NAME}, for a name on the list. */
    public static String command(String name) {
        if (!allowed(name)) throw new IllegalArgumentException("property not allowed: " + name);
        return "prop " + name;
    }
}
