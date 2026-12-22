package io.github.bubbagum88.questshell.core.services;

import java.util.List;

/**
 * App lock state (spec 57; stream 5, docs/SERVICE-APPLOCK.md): which apps are
 * locked and the master switch, kept under stock's preference names. This is
 * state only: asking for the device lock stays with the caller (core's
 * AppLock and its Prompt), which calls {@link #setLocked} only after a
 * correct entry.
 */
public interface AppLocks {

    /** The locked packages, in the order they were locked. */
    List<String> lockedPackages();

    /** Stock's master switch; on once any app has been locked. */
    boolean enabled();

    /** Stock's rule: listed, master switch on, and a device lock set. */
    boolean isLocked(String packageName, boolean deviceLockSet);

    /** Add or remove one app; locking also turns the master switch on. */
    void setLocked(String packageName, boolean locked);

    /** Records the app a launch is waiting on, so an unlock dialog can name it. */
    void setLaunching(String packageName);

    /** Called after the list or switch changed (from any writer). */
    void watch(Runnable listener);

    void unwatch(Runnable listener);

    final class Holder {
        private static volatile AppLocks instance;

        private Holder() {}

        public static void set(AppLocks locks) { instance = locks; }

        /** The running service, or null when it is not in this build or process. */
        public static AppLocks get() { return instance; }
    }
}
