package io.github.bubbagum88.questshell.service.library;

import java.util.List;

import io.github.bubbagum88.questshell.core.services.Library;

/**
 * The library's decisions, kept free of Android so they run in unit tests
 * (docs/SERVICE-LIBRARY.md). Column names and values are stock's (OCMS
 * library table and its public provider, read from the v50 decompile);
 * how a value is worked out from a package's manifest is ours, because stock
 * takes those values from Meta's store.
 */
final class LibraryRules {
    /** Activity category many Quest apps declare instead of the launcher's. */
    static final String CATEGORY_VR = "com.oculus.intent.category.VR";
    /** Manifest feature a 6DoF app declares. */
    static final String FEATURE_HEADTRACKING = "android.hardware.vr.headtracking";
    /** Older Quest/Go apps mark VR with this application meta-data. */
    static final String GEAR_VR_MODE = "com.samsung.android.vr.application.mode";

    // Stock's enum names (library model: platform and head tracking).
    static final String PLATFORM_VR = "ANDROID_6DOF";
    static final String PLATFORM_FLAT = "ANDROID";
    static final String TRACKING_UNKNOWN = "UNKNOWN";
    static final String TRACKING_ALLOW_6DOF = "ALLOW_6DOF";
    static final String TRACKING_REQUIRE_6DOF = "REQUIRE_6DOF";

    /** Stock's public provider: exactly these three columns, in this order. */
    static final String[] PUBLIC_COLUMNS = {"platform", "head_tracking", "system_ui_as_overlay_mode"};
    /**
     * Stock's library column names for what Android can answer, then Betta's own
     * (is_vr onward). install_status is stock's free-text column; we leave it null.
     */
    static final String[] APP_COLUMNS = {"package_name", "name", "latest_version_code",
            "latest_version_name", "installation_size", "status", "install_status", "platform",
            "head_tracking", "system_ui_as_overlay_mode", "is_vr", "is_system", "installer",
            "first_install_time", "last_update_time"};

    private LibraryRules() {}

    /** Gear VR mode values that mean the app runs in VR. */
    static boolean gearVrMode(String mode) {
        return "vr_only".equals(mode) || "dual".equals(mode);
    }

    /**
     * An app is listed when it is enabled, is not Betta, and has something to
     * launch: a launcher activity or a VR-category activity (same rule as
     * core's Catalog, so the Library and this list agree).
     */
    static boolean listed(boolean enabled, boolean self, boolean hasLauncher, boolean hasVrActivity) {
        return enabled && !self && (hasLauncher || hasVrActivity);
    }

    static String platform(boolean vr) {
        return vr ? PLATFORM_VR : PLATFORM_FLAT;
    }

    /**
     * Head tracking from the manifest: the headtracking feature required means
     * REQUIRE_6DOF, declared but optional means ALLOW_6DOF. With no feature we
     * say UNKNOWN rather than guess 3DoF, which is what stock answers for an
     * app it has no store data for. {@code featureRequired} is null when the
     * feature is not declared.
     */
    static String headTracking(boolean vr, Boolean featureRequired) {
        if (!vr || featureRequired == null) return TRACKING_UNKNOWN;
        return featureRequired ? TRACKING_REQUIRE_6DOF : TRACKING_ALLOW_6DOF;
    }

    /** Who may read full rows: root, system, or Betta itself. The public path is open. */
    static boolean mayReadFull(int callingUid, int ownUid) {
        return callingUid == 0 || callingUid == 1000 || callingUid == ownUid;
    }

    enum Route { APPS, APP, PUBLIC_APPS, PUBLIC_APP }

    /** Stock's paths: apps, apps/&lt;package&gt;; public ones under public/. Null if unknown. */
    static Route route(List<String> segments) {
        if (segments == null || segments.isEmpty()) return null;
        boolean pub = "public".equals(segments.get(0));
        List<String> rest = pub ? segments.subList(1, segments.size()) : segments;
        if (rest.isEmpty() || !"apps".equals(rest.get(0))) return null;
        if (rest.size() == 1) return pub ? Route.PUBLIC_APPS : Route.APPS;
        if (rest.size() == 2 && !rest.get(1).isEmpty()) return pub ? Route.PUBLIC_APP : Route.APP;
        return null;
    }

    static Object[] publicRow(Library.App a) {
        return new Object[]{a.platform, a.headTracking, null};
    }

    static Object[] appRow(Library.App a) {
        return new Object[]{a.packageName, a.name, a.versionCode, a.versionName,
                a.installationSize, Library.STATUS_INSTALLED, null,
                a.platform, a.headTracking, null, a.vr ? 1 : 0, a.system ? 1 : 0, a.installer,
                a.firstInstallTime, a.lastUpdateTime};
    }
}
