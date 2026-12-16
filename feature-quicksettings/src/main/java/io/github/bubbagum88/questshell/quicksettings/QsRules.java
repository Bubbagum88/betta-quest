package io.github.bubbagum88.questshell.quicksettings;

import io.github.bubbagum88.questshell.core.Playspace;

/**
 * The quick-settings panel's rules, rewritten from stock SystemUX 455910822's
 * quick-settings panel app (its view model and button helper; read 2026-12-16,
 * behaviour only). Pure Java so each rule has a unit test. Values and limits
 * are stock's; where Betta differs it says so.
 */
final class QsRules {
    private QsRules() {}

    // --- Battery colours (stock: at or under 10 % negative, at or under 20 % warning) ---

    static final int BATTERY_CRITICAL = 10;
    static final int BATTERY_LOW = 20;

    enum Level { NORMAL, LOW, CRITICAL, DISCONNECTED }

    /** Colour class for a battery icon. Stock uses the same curve for controllers. */
    static Level batteryLevel(int percent, boolean connected) {
        if (!connected) return Level.DISCONNECTED;
        if (percent <= BATTERY_CRITICAL) return Level.CRITICAL;
        if (percent <= BATTERY_LOW) return Level.LOW;
        return Level.NORMAL;
    }

    /** Spec 59 colour roles: negative F05F69, warning F58C28, primary icon, disabled white 30 %. */
    static int batteryColor(Level level, int primaryIcon) {
        switch (level) {
            case CRITICAL: return 0xFFF05F69;
            case LOW: return 0xFFF58C28;
            case DISCONNECTED: return 0x4CFFFFFF;
            default: return primaryIcon;
        }
    }

    /** Stock writes battery as "%d%%" with no space. */
    static String percent(int value) {
        return Math.max(0, Math.min(100, value)) + "%";
    }

    static int batteryPercent(int level, int scale) {
        if (level < 0 || scale <= 0) return -1;
        return Math.round(level * 100f / scale);
    }

    // --- Date (stock: the locale's best pattern for "EEE, MMM d, yyyy") ---

    static final String DATE_SKELETON = "EEE, MMM d, yyyy";

    // --- Volume (stock slider 0-255; write rounds, read truncates) ---

    static final int VOLUME_MAX = 255;

    /** Slider (0-255) to a stream index: stock rounds {@code v / 255 * max}. */
    static int volumeIndex(int slider, int max) {
        if (max <= 0) return 0;
        int s = Math.max(0, Math.min(VOLUME_MAX, slider));
        return Math.round(s / 255f * max);
    }

    /** Stream index to the slider: stock truncates {@code index / max * 255}. */
    static int volumeSlider(int index, int max) {
        if (max <= 0) return 0;
        int i = Math.max(0, Math.min(max, index));
        return (int) ((float) i / max * 255);
    }

    // --- Brightness (stock slider 0-99: runtime brightness minus one) ---

    static final int BRIGHTNESS_MAX = 99;

    /**
     * Stock writes the VR runtime's brightness. Lineage has no such runtime call
     * yet, so Betta writes Android's screen_brightness (1-255) through its root
     * helper; whether that reaches the Quest 1 panel is a headset check.
     */
    static int brightnessToAndroid(int slider) {
        int s = Math.max(0, Math.min(BRIGHTNESS_MAX, slider));
        return Math.max(1, Math.round((s + 1) / 100f * 255));
    }

    static int brightnessFromAndroid(int value) {
        int v = Math.max(1, Math.min(255, value));
        return Math.max(0, Math.min(BRIGHTNESS_MAX, Math.round(v / 255f * 100) - 1));
    }

    // --- Night shift: taps under 250 ms apart are dropped, an accepted tap acts 250 ms later ---

    static final long NIGHT_SHIFT_DELAY_MS = 250;

    /** Stock: a tap acts only if over 250 ms passed since the last tap; every tap restarts the clock. */
    static final class NightShiftGate {
        private long last = Long.MIN_VALUE / 2;

        boolean tap(long nowMs) {
            boolean accept = nowMs - last > NIGHT_SHIFT_DELAY_MS;
            last = nowMs;
            return accept;
        }
    }

    // --- Guardian tile ---

    /** Stock's bound types: 2 stationary, 4 desk, 5 couch, anything else roomscale. */
    static String guardianLabel(boolean on, int boundType) {
        if (!on) return "Off";
        switch (boundType) {
            case 2: return "Stationary";
            case 4: return "Desk";
            case 5: return "Couch";
            default: return "Roomscale";
        }
    }

    /**
     * Betta on Lineage: Monado's playspace stands in for Meta's Guardian. A
     * boundary means roomscale, a floor alone stationary, nothing off.
     */
    static String guardianLabel(Playspace.Status status) {
        if (status == null || !status.floorSet) return guardianLabel(false, 0);
        return guardianLabel(true, status.hasBoundary() ? 1 : 2);
    }

    /** Stock: in 3DoF the tile opens the tracking-off dialog, else the adjust dialog. */
    static String guardianRoute(boolean trackingIn3Dof) {
        return trackingIn3Dof ? "systemux://dialog/tracking-off" : "systemux://dialog/guardian-adjust";
    }

    // --- Wi-Fi tile subtitle (the binding that sets it was not decompiled: our words) ---

    static String wifiSubtitle(Boolean enabled, boolean connected) {
        if (enabled == null) return "Unknown";
        if (!enabled) return "Off";
        return connected ? "Connected" : "Not connected";
    }

    // --- Tooltips (stock: one text per toggle; the "on" text for mic is "Unmute microphone") ---

    static String micTooltip(boolean muted) {
        return muted ? "Unmute microphone" : "Mute microphone";
    }
}
