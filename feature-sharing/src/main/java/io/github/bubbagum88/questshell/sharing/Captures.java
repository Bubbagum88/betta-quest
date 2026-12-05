package io.github.bubbagum88.questshell.sharing;

/**
 * How Betta asks the headset to take a photo or record a video (spec 22),
 * kept apart from Android so it can be tested ({@code CapturesTest}).
 *
 * <p>SystemUX captures nothing itself: it calls Horizon's media service with
 * {@code startService} and the firmware writes the files to
 * {@code /sdcard/Oculus}. Betta calls the same service with the same actions
 * (the identifiers are carried as read from the decompile so the firmware
 * recognises them). Meta's cloud auto-sync, unsync and share sheet are
 * dropped (spec 22, "our deliberate changes"); sharing a finished capture
 * goes through Android's own share intent from the Files panel instead.
 *
 * <p>Whether Horizon's service accepts a call from a non-Meta caller, and the
 * key the start call hands its result receiver under, were not read from the
 * decompile — both are headset checks (spec 22).
 */
public final class Captures {
    private Captures() {}

    /** Horizon's media service, which does the actual capturing. */
    public static final String HORIZON_PACKAGE = "com.oculus.horizon";
    public static final String MEDIA_SERVICE =
            "com.oculus.horizon.service_media.OVRMediaService";

    /** Intent actions the service answers to (spec 22). */
    public static final String ACTION_PHOTO = "com.oculus.horizon.TAKE_SCREENSHOT";
    public static final String ACTION_START_VIDEO = "com.oculus.horizon.START_CAPTURE_TO_DISK";
    public static final String ACTION_STOP_VIDEO = "com.oculus.horizon.STOP_CAPTURE_TO_DISK";

    /** The id the stop call names the recording it started (spec 22). */
    public static final String EXTRA_RECORDING_UUID = "recording_uuid";

    /** Where the start call names who asked, for the firmware's own records. */
    public static final String EXTRA_CAPTURE_ENTRY_POINT = "capture_entry_point";
    public static final String ENTRY_POINT = "betta_sharing";

    public enum Command { PHOTO, START_VIDEO, STOP_VIDEO }

    /** The intent action for a command. */
    public static String action(Command command) {
        switch (command) {
            case PHOTO: return ACTION_PHOTO;
            case START_VIDEO: return ACTION_START_VIDEO;
            case STOP_VIDEO: return ACTION_STOP_VIDEO;
            default: throw new IllegalArgumentException("unknown command");
        }
    }

    /** The record button's label, which turns to "Stop" while recording. */
    public static String recordLabel(boolean recording) {
        return recording ? "Stop recording" : "Record video";
    }
}
