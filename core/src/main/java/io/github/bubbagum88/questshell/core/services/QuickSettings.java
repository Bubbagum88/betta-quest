package io.github.bubbagum88.questshell.core.services;

/**
 * The quick-settings state Betta's panel shows (service-quicksettings,
 * stream 5; spec 14). The values live where stock keeps them: Meta's
 * settings keys in Betta's settings store ({@link Preferences}), volume in
 * Android's media stream. A UI reads and sets through this and redraws on
 * {@link #watch}; it never depends on the service module.
 */
public interface QuickSettings {
    boolean micMuted();
    void setMicMuted(boolean on);

    boolean doNotDisturb();
    /** Turning it off also clears the immersive twin, as stock. */
    void setDoNotDisturb(boolean on);

    boolean handTracking();
    void setHandTracking(boolean on);

    /** Media volume on stock's 0-255 slider scale. */
    int volume();
    void setVolume(int value255);

    /** Stock hides a controller's battery row when it isn't connected or hands are on. */
    boolean controllerBatteryShown(boolean controllerConnected);

    /** Called on the main thread after any of the above changes. */
    void watch(Runnable listener);
    void unwatch(Runnable listener);

    final class Holder {
        private static volatile QuickSettings instance;

        private Holder() {}

        public static void set(QuickSettings q) { instance = q; }

        public static QuickSettings get() { return instance; }
    }
}
