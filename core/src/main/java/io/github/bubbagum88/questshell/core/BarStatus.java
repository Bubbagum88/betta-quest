package io.github.bubbagum88.questshell.core;

/**
 * The universal bar's status rules (quest1-DECOMP spec 60 section 7): the
 * clock text, which battery step and colour to show, and which Wi-Fi icon.
 * Pure, so it is tested; the bar view feeds it from the system broadcasts
 * (minute tick, battery, Wi-Fi state/RSSI/scan) and draws Betta's own glyphs.
 */
public final class BarStatus {
    private BarStatus() {}

    /** Battery at or under this fraction is drawn in the negative (red) colour. */
    public static final float BATTERY_CRITICAL = 0.10f;
    /** Battery at or under this fraction (and above critical) is drawn in the warning colour. */
    public static final float BATTERY_LOW = 0.20f;
    /** Stock pushes battery changes to the view at most this often. */
    public static final long BATTERY_UPDATE_MS = 1500;
    /** Wi-Fi signal is put on a scale of this many levels (0, 1, 2). */
    public static final int WIFI_LEVELS = 3;

    public enum Tint { NORMAL, LOW, CRITICAL }

    public enum Wifi {
        /** Radio off: the "off" glyph, in the secondary icon colour. */
        OFF,
        /** On but not connected, or connected without validated internet: the slashed glyph. */
        NO_INTERNET,
        LOW,
        MID,
        FULL
    }

    /**
     * The clock as the bar shows it: the locale's short time with the AM/PM
     * marker taken out and the spaces trimmed ("4:05 PM" becomes "4:05";
     * a 24-hour "16:05" stays). {@code meridiem} is the marker for the same
     * moment in the same locale (what "a" formats to); null or empty when
     * the locale has none.
     */
    public static String clock(String shortTime, String meridiem) {
        if (shortTime == null) return "";
        String s = shortTime;
        if (meridiem != null && !meridiem.isEmpty()) {
            int at = s.indexOf(meridiem);
            if (at >= 0) s = s.substring(0, at) + s.substring(at + meridiem.length());
        }
        return s.trim();
    }

    /** The battery fraction from the broadcast's level and scale, or -1 when unknown. */
    public static float fraction(int level, int scale) {
        if (level < 0 || scale <= 0) return -1f;
        return Math.min(1f, level / (float) scale);
    }

    /**
     * Which of the 11 battery steps to draw (0 = empty ... 10 = full):
     * {@code ceil(fraction * 10)}, so any charge above a step shows the next
     * one up (5% shows the 10% step). Unknown (negative) shows full.
     */
    public static int batteryStep(float fraction) {
        if (fraction < 0f) return 10;
        int step = (int) Math.ceil(fraction * 10f);
        return Math.max(0, Math.min(10, step));
    }

    /** The battery colour role for a fraction. Unknown is normal. */
    public static Tint batteryTint(float fraction) {
        if (fraction < 0f) return Tint.NORMAL;
        if (fraction <= BATTERY_CRITICAL) return Tint.CRITICAL;
        if (fraction <= BATTERY_LOW) return Tint.LOW;
        return Tint.NORMAL;
    }

    /**
     * The Wi-Fi glyph. {@code level} is the signal on the 3-level scale
     * (Android's {@code WifiManager.calculateSignalLevel(rssi, 3)}).
     */
    public static Wifi wifi(boolean radioOn, boolean connected, boolean validated, int level) {
        if (!radioOn) return Wifi.OFF;
        if (!connected || !validated) return Wifi.NO_INTERNET;
        if (level >= 2) return Wifi.FULL;
        if (level == 1) return Wifi.MID;
        return Wifi.LOW;
    }
}
