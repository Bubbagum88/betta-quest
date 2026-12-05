package io.github.bubbagum88.questshell.files;

import java.util.Locale;

/**
 * Where the headset's captures live and how to label them (spec 22), kept
 * apart from Android so it can be tested ({@code MediaFilesTest}).
 *
 * <p>Betta reads the same two folders the stock capture pipeline writes to —
 * screenshots and video recordings under {@code /sdcard/Oculus} — with no
 * Meta cloud sync.
 */
public final class MediaFiles {
    private MediaFiles() {}

    public static final String SCREENSHOTS = "/Oculus/Screenshots/";
    public static final String VIDEOSHOTS = "/Oculus/VideoShots/";

    public enum Kind { PHOTO, VIDEO, OTHER }

    /** A capture is a file under either Oculus capture folder. */
    public static boolean isCapture(String path) {
        return path != null && (path.contains(SCREENSHOTS) || path.contains(VIDEOSHOTS));
    }

    /** Photo, video or other — from the MIME type, falling back to the folder. */
    public static Kind kind(String path, String mime) {
        if (mime != null) {
            if (mime.startsWith("image/")) return Kind.PHOTO;
            if (mime.startsWith("video/")) return Kind.VIDEO;
        }
        if (path != null) {
            if (path.contains(SCREENSHOTS)) return Kind.PHOTO;
            if (path.contains(VIDEOSHOTS)) return Kind.VIDEO;
        }
        return Kind.OTHER;
    }

    /** A human size: "0 B", "900 B", "1.0 KB", "3.4 MB", "1.1 GB". */
    public static String formatSize(long bytes) {
        if (bytes < 0) return "";
        if (bytes < 1024) return bytes + " B";
        String[] units = {"KB", "MB", "GB", "TB"};
        double value = bytes;
        int unit = -1;
        do {
            value /= 1024;
            unit++;
        } while (value >= 1024 && unit < units.length - 1);
        return String.format(Locale.US, "%.1f %s", value, units[unit]);
    }
}
