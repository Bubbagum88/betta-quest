package io.github.bubbagum88.questshell.core.services;

import java.util.List;

/**
 * The app library backend (stream 5, docs/SERVICE-LIBRARY.md): the installed,
 * launchable apps, built from Android's package manager alone, with stock's
 * library column names and values. UI modules read it through
 * {@link Holder}; they never depend on the service module.
 */
public interface Library {

    /** Stock's status value (app status enum name) for an installed app; the only one we report. */
    String STATUS_INSTALLED = "INSTALLED";

    /** One app, with the fields stock's library rows carry that Android can answer. */
    final class App {
        public final String packageName;
        public final String name;
        public final long versionCode;
        public final String versionName;
        /** APK bytes on disk. */
        public final long installationSize;
        /** Stock's platform value: ANDROID_6DOF for VR apps, ANDROID for flat ones. */
        public final String platform;
        /** Stock's head tracking value: UNKNOWN, REQUIRE_3DOF, ALLOW_6DOF or REQUIRE_6DOF. */
        public final String headTracking;
        public final boolean vr;
        public final boolean system;
        /** Package that installed it, or null. */
        public final String installer;
        public final long firstInstallTime;
        public final long lastUpdateTime;

        public App(String packageName, String name, long versionCode, String versionName,
                   long installationSize, String platform, String headTracking, boolean vr,
                   boolean system, String installer, long firstInstallTime, long lastUpdateTime) {
            this.packageName = packageName;
            this.name = name;
            this.versionCode = versionCode;
            this.versionName = versionName;
            this.installationSize = installationSize;
            this.platform = platform;
            this.headTracking = headTracking;
            this.vr = vr;
            this.system = system;
            this.installer = installer;
            this.firstInstallTime = firstInstallTime;
            this.lastUpdateTime = lastUpdateTime;
        }
    }

    /** Every listed app, sorted by name. */
    List<App> apps();

    /** One app, or null when it is not listed. */
    App app(String packageName);

    /** Called on the main thread after the list changed. */
    void watch(Runnable listener);

    void unwatch(Runnable listener);

    final class Holder {
        private static volatile Library instance;

        private Holder() {}

        public static void set(Library library) { instance = library; }

        /** The running library, or null when the service is not in this build or process. */
        public static Library get() { return instance; }
    }
}
