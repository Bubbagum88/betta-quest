package io.github.bubbagum88.questshell.core;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Which homes (environments) exist and which one is chosen, from spec 48
 * (the {@code scene.zip} file) and spec 50 (preferences, the list rule, the
 * safe uninstall order). Pure logic: it builds shell commands and decides,
 * it never runs anything.
 */
public final class HomeEnvironments {
    private HomeEnvironments() {}

    public static final String SELECTED_KEY = "environment_selected";
    public static final String DEFAULT_KEY = "environment_default";
    /** Quest 1's built-in home, used when both keys are empty (spec 50 section 1). */
    public static final String QUEST1_FALLBACK = "com.oculus.environment.prod.dome";
    /** Betta's own original dome, shipped inside Betta Home. */
    public static final String BETTA_DOME = "betta:dome";
    public static final String PASSTHROUGH = "passthrough";
    public static final String SCENE_ASSET = "assets/scene.zip";

    private static final String[] STOCK_PREFIXES = {
            "com.oculus.environment.prod.", "com.meta.environment.prod."};
    private static final Pattern PACKAGE = Pattern.compile("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+");
    private static final Pattern APK_URI = Pattern.compile("apk://([^/]+)/assets/scene\\.zip");

    /** {@code apk://<package>/assets/scene.zip}. */
    public static String uri(String packageName) {
        return "apk://" + checkedPackage(packageName) + "/" + SCENE_ASSET;
    }

    /**
     * The package a preference value names: the host of an {@code apk://}
     * URI, {@link #PASSTHROUGH} for the passthrough home, or null when the
     * value is empty, {@code default} or not a home URI.
     */
    public static String packageOf(String value) {
        if (value == null) return null;
        String v = value.trim();
        if (v.isEmpty() || v.equals("default")) return null;
        if (v.startsWith("system:///passthrough")) return PASSTHROUGH;
        Matcher m = APK_URI.matcher(v);
        if (m.matches() && PACKAGE.matcher(m.group(1)).matches()) return m.group(1);
        return null;
    }

    /**
     * Spec 50 section 1: the selected home, else the default, else the
     * device fallback. Never null.
     */
    public static String active(String selected, String defaultValue, String fallback) {
        String s = packageOf(selected);
        if (s != null) return s;
        String d = packageOf(defaultValue);
        return d != null ? d : fallback;
    }

    /** Stock homes carry no meta-data; they are found by name and the scene asset. */
    public static boolean isStockName(String packageName) {
        if (packageName == null) return false;
        for (String p : STOCK_PREFIXES) if (packageName.startsWith(p)) return true;
        return false;
    }

    /** What the package scan sees of one installed package. */
    public static final class Candidate {
        public final String packageName;
        /** {@code com.oculus.environmentVersion} meta-data, 0 when absent. */
        public final int environmentVersion;
        public final boolean hasSceneAsset;

        public Candidate(String packageName, int environmentVersion, boolean hasSceneAsset) {
            this.packageName = packageName;
            this.environmentVersion = environmentVersion;
            this.hasSceneAsset = hasSceneAsset;
        }
    }

    /** A home the user can choose. */
    public static final class Home {
        public final String packageName;
        public final boolean stock;
        public Home(String packageName, boolean stock) {
            this.packageName = packageName;
            this.stock = stock;
        }
    }

    /**
     * The list rule of spec 50 section 8: packages with environmentVersion
     * &gt;= 1, plus stock-named packages that hold {@code assets/scene.zip}.
     * Order is kept.
     */
    public static List<Home> list(List<Candidate> installed) {
        List<Home> out = new ArrayList<>();
        for (Candidate c : installed) {
            if (c.packageName == null || !PACKAGE.matcher(c.packageName).matches()) continue;
            boolean stock = isStockName(c.packageName);
            if (c.environmentVersion >= 1 || (stock && c.hasSceneAsset)) {
                out.add(new Home(c.packageName, stock));
            }
        }
        return out;
    }

    /** Writes the choice: Meta's key, so Meta's own page follows it. */
    public static String applyCommand(String packageName) {
        return MetaPreferences.setUriCommand(SELECTED_KEY, uri(packageName));
    }

    /** Back to the default: clears the selection. */
    public static String resetCommand() {
        return MetaPreferences.TOOL + " --reset " + SELECTED_KEY;
    }

    /** What to run to remove a home, in the safe order (spec 50 section 8). */
    public static List<String> uninstallCommands(String packageName, String selected,
                                                 String defaultValue, String fallback) {
        String pkg = checkedPackage(packageName);
        List<String> out = new ArrayList<>();
        if (pkg.equals(fallback)) return out;  // the device fallback is never removed
        if (pkg.equals(packageOf(defaultValue))) return out;
        if (pkg.equals(packageOf(selected))) out.add(resetCommand());
        out.add("pm uninstall " + pkg);
        return out;
    }

    private static String checkedPackage(String name) {
        if (name == null || !PACKAGE.matcher(name).matches()) {
            throw new IllegalArgumentException("not a package name: " + name);
        }
        return name;
    }
}
