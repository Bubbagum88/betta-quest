package io.github.bubbagum88.questshell.core;

import java.util.Calendar;
import java.util.Locale;

/**
 * Where Betta's root screen grab (Lineage, no Horizon media service) saves
 * its files. The root helper builds every path from here, so the Sharing
 * panel's Recent grid (which reads {@code /Oculus/Screenshots/} and
 * {@code /Oculus/VideoShots/}) finds them, and no path ever comes from the
 * app's side of the socket.
 *
 * <p>Names are {@code Betta_YYYYMMDD-HHMMSS.png} / {@code .mp4}, local time,
 * so they sort by time and never collide with Meta's own capture names.
 */
public final class ScreenGrab {
    public static final String PHOTO_DIR = "/sdcard/Oculus/Screenshots";
    public static final String VIDEO_DIR = "/sdcard/Oculus/VideoShots";
    /** Bit rate for screenrecord, 20 Mbit/s, set explicitly rather than left to the tool's default. */
    public static final String VIDEO_BIT_RATE = "20000000";
    /** Android 10's screenrecord stops by itself after this many seconds. */
    public static final int VIDEO_LIMIT_SECONDS = 180;

    private ScreenGrab() {}

    public static String photoPath(Calendar when) {
        return PHOTO_DIR + "/Betta_" + stamp(when) + ".png";
    }

    public static String videoPath(Calendar when) {
        return VIDEO_DIR + "/Betta_" + stamp(when) + ".mp4";
    }

    /** True for a name this class made (so stop scans only Betta's own newest video). */
    public static boolean isBettaVideo(String name) {
        return name != null && name.matches("Betta_\\d{8}-\\d{6}\\.mp4");
    }

    static String stamp(Calendar c) {
        return String.format(Locale.US, "%04d%02d%02d-%02d%02d%02d",
                c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH),
                c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), c.get(Calendar.SECOND));
    }
}
