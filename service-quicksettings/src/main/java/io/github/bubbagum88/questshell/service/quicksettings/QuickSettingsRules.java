package io.github.bubbagum88.questshell.service.quicksettings;

/**
 * Stock's quick-settings rules (spec 14; SystemUX's quick-settings view
 * model and the mic service, v50), pure.
 */
final class QuickSettingsRules {
    // Stock's settings key names (interop: other apps read the same names).
    static final String MIC_MUTED = "mic_muted";
    static final String DND = "do_not_disturb";
    static final String IMMERSIVE_DND = "immersive_do_not_disturb";
    static final String HAND_TRACKING = "hand_tracking_enabled";

    /** Stock's slider range. */
    static final int SLIDER_MAX = 255;

    /** Owner name for the keys in the settings store. */
    static final String OWNER = "io.github.bubbagum88.betta";

    private QuickSettingsRules() {}

    /**
     * The keys in stock's schema format. All default to false (stock reads
     * each with false as the fallback). Writable by other packages, as
     * stock's other system apps set them too.
     */
    static String schema() {
        StringBuilder sb = new StringBuilder("{\"add\":true,\"schemas\":[{\"packageName\":\"")
                .append(OWNER).append("\",\"contents\":[");
        String[] keys = {MIC_MUTED, DND, IMMERSIVE_DND, HAND_TRACKING};
        for (int i = 0; i < keys.length; i++) {
            if (i > 0) sb.append(',');
            sb.append("{\"key\":\"").append(keys[i])
                    .append("\",\"type\":\"boolean\",\"default\":\"false\",\"scope\":\"user\",\"hasWritePermission\":true}");
        }
        return sb.append("]}]}").toString();
    }

    /** Stream volume to the 0-255 slider (float maths; see docs). */
    static int toSlider(int stream, int max) {
        if (max <= 0) return 0;
        int s = Math.max(0, Math.min(stream, max));
        return (int) ((float) s / max * SLIDER_MAX);
    }

    /** The 0-255 slider to a stream volume, rounded as stock. */
    static int fromSlider(int value, int max) {
        int v = Math.max(0, Math.min(value, SLIDER_MAX));
        return Math.round(v / (float) SLIDER_MAX * max);
    }

    /** Stock's mic service: muted when the user muted it, or when the headset sleeps. */
    static boolean micShouldMute(boolean micMutedSetting, boolean asleep) {
        return micMutedSetting || asleep;
    }

    // Android's interruption filters (NotificationManager.INTERRUPTION_FILTER_*).
    static final int FILTER_UNKNOWN = 0;
    static final int FILTER_ALL = 1;
    static final int FILTER_PRIORITY = 2;

    /**
     * Ours, not stock's: Betta mirrors do_not_disturb into Android's own do not
     * disturb so Android's apps and Betta's toast rules follow the same switch.
     * On means Android's priority-only mode (what Android's own tile turns on).
     */
    static int androidFilterFor(boolean doNotDisturb) {
        return doNotDisturb ? FILTER_PRIORITY : FILTER_ALL;
    }

    /** Android's filter as do_not_disturb: anything but "all" is on; unknown says nothing. */
    static Boolean doNotDisturbFrom(int filter) {
        if (filter == FILTER_UNKNOWN) return null;
        return filter != FILTER_ALL;
    }

    /**
     * Whether Android must be changed to match. A stricter Android mode
     * (alarms only, total silence) already counts as on and is left alone.
     */
    static boolean androidNeedsChange(boolean doNotDisturb, int filter) {
        Boolean now = doNotDisturbFrom(filter);
        return now == null || now != doNotDisturb;
    }

    static boolean controllerBatteryShown(boolean connected, boolean handTracking) {
        return connected && !handTracking;
    }
}
