package io.github.bubbagum88.questshell.core;

/**
 * The per-app actions Settings can ask the root helper for on LineageOS
 * (spec 28 permissions, spec 05 apps): force stop, clear data, uninstall,
 * grant or revoke a runtime permission. Pure Java. Both Settings (building
 * the line) and the helper (checking it before it runs anything) use this, so
 * the helper only ever sees a plain package name, a permission from the fixed
 * list, and never one of the system's own packages.
 */
public final class AppCommands {
    private AppCommands() {}

    /** Runtime permissions Settings can switch, {label, name}. */
    public static final String[][] PERMISSIONS = {
            {"Camera", "android.permission.CAMERA"},
            {"Microphone", "android.permission.RECORD_AUDIO"},
            {"Location (precise)", "android.permission.ACCESS_FINE_LOCATION"},
            {"Location (approximate)", "android.permission.ACCESS_COARSE_LOCATION"},
            {"Files (read)", "android.permission.READ_EXTERNAL_STORAGE"},
            {"Files (write)", "android.permission.WRITE_EXTERNAL_STORAGE"},
            {"Contacts", "android.permission.READ_CONTACTS"},
            {"Phone state", "android.permission.READ_PHONE_STATE"},
            {"Body sensors", "android.permission.BODY_SENSORS"},
    };

    private static final String PACKAGE = "[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+";
    private static final String[] PROTECTED_PREFIXES = {
            "android.", "com.android.", "org.lineageos.", "com.oculus.", "io.github.bubbagum88.",
    };

    public static boolean permissionAllowed(String name) {
        for (String[] row : PERMISSIONS) if (row[1].equals(name)) return true;
        return false;
    }

    /** True for the system's own packages and Betta's: never stopped, cleared or removed from here. */
    public static boolean isProtected(String pkg) {
        if (pkg == null) return true;
        for (String prefix : PROTECTED_PREFIXES) if (pkg.startsWith(prefix)) return true;
        return pkg.equals("android");
    }

    /** Why the action can't run on this package, or null when it can. */
    public static String check(String pkg) {
        if (pkg == null || !pkg.matches(PACKAGE)) return "not a package name";
        if (isProtected(pkg)) return "a system package";
        return null;
    }

    private static String line(String verb, String pkg) {
        String why = check(pkg);
        if (why != null) throw new IllegalArgumentException(pkg + ": " + why);
        return "app " + verb + " " + pkg;
    }

    public static String stop(String pkg) { return line("stop", pkg); }

    public static String clear(String pkg) { return line("clear", pkg); }

    public static String uninstall(String pkg) { return line("uninstall", pkg); }

    /** {@code perm grant|revoke PACKAGE PERMISSION}. */
    public static String permission(String pkg, String permission, boolean grant) {
        String why = check(pkg);
        if (why != null) throw new IllegalArgumentException(pkg + ": " + why);
        if (!permissionAllowed(permission)) throw new IllegalArgumentException("permission not allowed: " + permission);
        return "perm " + (grant ? "grant " : "revoke ") + pkg + " " + permission;
    }
}
