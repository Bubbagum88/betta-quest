package io.github.bubbagum88.questshell.core;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Which home the user has, which homes exist, and the commands that change
 * it (spec 50; the file a home is made of is spec 48). Pure rules: it reads
 * nothing and runs nothing, so every decision here is tested on a PC.
 *
 * <p>Betta's own dome is not a package. It is what Betta Home draws when no
 * package is chosen, or when the chosen one cannot be loaded.
 */
public final class HomeEnvironments {
    private HomeEnvironments() {}

    public static final String KEY_SELECTED = "environment_selected";
    public static final String KEY_DEFAULT = "environment_default";
    /** Spec 50 section 1: the Quest 1 fallback when both keys are empty. */
    public static final String QUEST1_FALLBACK = "com.oculus.environment.prod.dome";
    public static final String PASSTHROUGH_URI = "system:///passthrough/";
    /** The pseudo-package spec 50 section 1 gives the passthrough home. */
    public static final String PASSTHROUGH = "passthrough";
    /** Meta-data a sideloaded home carries (spec 50 section 2, rule b). */
    public static final String META_VERSION = "com.oculus.environmentVersion";

    private static final String[] STOCK_PREFIXES = {
            "com.oculus.environment.prod.", "com.meta.environment.prod."};
    private static final Pattern PACKAGE = Pattern.compile("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+");

    /** What Betta Home should draw. */
    public enum Kind { BETTA_DOME, SCENE, PASSTHROUGH }

    /** An installed package, as far as the list rule needs to know it. */
    public static final class Candidate {
        public final String packageName;
        /** {@link #META_VERSION} from the manifest, 0 when absent. */
        public final int environmentVersion;
        /** The package holds {@code assets/scene.zip}. */
        public final boolean hasScene;

        public Candidate(String packageName, int environmentVersion, boolean hasScene) {
            this.packageName = packageName;
            this.environmentVersion = environmentVersion;
            this.hasScene = hasScene;
        }
    }

    public static boolean isPackageName(String s) {
        return s != null && PACKAGE.matcher(s).matches();
    }

    public static String sceneUri(String packageName) {
        requirePackage(packageName);
        return "apk://" + packageName + "/assets/scene.zip";
    }

    /** The package a stored value names; null for empty, "default" or anything else. */
    public static String packageOf(String value) {
        if (value == null) return null;
        String v = value.trim();
        if (v.equals(PASSTHROUGH_URI)) return PASSTHROUGH;
        if (!v.startsWith("apk://")) return null;
        String rest = v.substring("apk://".length());
        int slash = rest.indexOf('/');
        String pkg = slash < 0 ? rest : rest.substring(0, slash);
        return isPackageName(pkg) ? pkg : null;
    }

    /** Spec 50 section 1: selected, else default, else none. */
    public static String activePackage(String selected, String defaultValue) {
        String s = packageOf(selected);
        return s != null ? s : packageOf(defaultValue);
    }

    /** What to draw for the stored values; {@code loadable} says which packages Betta can read. */
    public static Kind kindFor(String selected, String defaultValue, java.util.Set<String> loadable) {
        String pkg = activePackage(selected, defaultValue);
        if (PASSTHROUGH.equals(pkg)) return Kind.PASSTHROUGH;
        if (pkg != null && loadable != null && loadable.contains(pkg)) return Kind.SCENE;
        return Kind.BETTA_DOME;
    }

    /** Spec 50 section 8: sideloaded homes by meta-data, stock homes by name and asset. */
    public static boolean isHome(Candidate c) {
        if (c == null || !isPackageName(c.packageName)) return false;
        if (c.environmentVersion >= 1) return true;
        if (!c.hasScene) return false;
        for (String prefix : STOCK_PREFIXES) {
            if (c.packageName.startsWith(prefix)) return true;
        }
        return false;
    }

    public static List<String> homes(List<Candidate> installed) {
        List<String> out = new ArrayList<>();
        if (installed == null) return out;
        for (Candidate c : installed) if (isHome(c)) out.add(c.packageName);
        java.util.Collections.sort(out);
        return out;
    }

    /** Never the device's fallback, and never the home the default key names. */
    public static boolean canUninstall(String packageName, String defaultValue) {
        if (!isPackageName(packageName)) return false;
        if (QUEST1_FALLBACK.equals(packageName)) return false;
        return !packageName.equals(packageOf(defaultValue));
    }

    /** Spec 50 section 8: if the home goes while selected, switch away first. */
    public static boolean mustResetBeforeUninstall(String packageName, String selected) {
        return packageName != null && packageName.equals(packageOf(selected));
    }

    public static String selectCommand(String packageName) {
        return MetaPreferences.TOOL + " --setc " + KEY_SELECTED + " '" + sceneUri(packageName) + "'";
    }

    public static String passthroughCommand() {
        return MetaPreferences.TOOL + " --setc " + KEY_SELECTED + " '" + PASSTHROUGH_URI + "'";
    }

    /** Back to the default home (and to Betta's dome when there is none). */
    public static String resetCommand() {
        return MetaPreferences.TOOL + " --reset " + KEY_SELECTED;
    }

    public static String uninstallCommand(String packageName) {
        requirePackage(packageName);
        return "pm uninstall " + packageName;
    }

    /**
     * The one root command that removes a home safely (spec 50 section 8):
     * back to the default first when it is the selected one, then the
     * uninstall. Null when the home may not be removed.
     */
    public static String safeUninstallCommand(String packageName, String selected, String defaultValue) {
        if (!canUninstall(packageName, defaultValue)) return null;
        String remove = uninstallCommand(packageName);
        if (!mustResetBeforeUninstall(packageName, selected)) return remove;
        return resetCommand() + " && " + remove;
    }

    private static void requirePackage(String packageName) {
        if (!isPackageName(packageName)) {
            throw new IllegalArgumentException("not a package name: " + packageName);
        }
    }
}
