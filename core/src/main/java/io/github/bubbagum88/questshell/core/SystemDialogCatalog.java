package io.github.bubbagum88.questshell.core;

/**
 * Which of Meta's system dialogs (spec 18) Betta shows and which it drops.
 *
 * <p>Betta's dialog host draws one dialog at a time for any panel (and, while
 * VrShell is still Meta's, for VrShell's own requests). Most of Meta's
 * common dialogs Betta keeps — an app needs a controller, not enough storage,
 * a file picker, the headset lock, Link notices, casting. The ones tied to a
 * Meta account, Meta cloud, account enforcement, livestreaming, or a Quest 2+
 * feature have nothing behind them on Betta, so Betta drops them and answers
 * the requester with {@link #DROPPED_ACTION} ({@code cancel}) rather than
 * leaving it waiting on a dialog that will never show (spec 18, "our
 * deliberate changes").
 *
 * <p>Pure logic, no Android, unit-tested ({@code SystemDialogCatalogTest}).
 * The dialog description/result wire format and the panel that renders it are
 * a separate layer.
 */
public final class SystemDialogCatalog {
    private SystemDialogCatalog() {}

    /** The id prefix Meta's common dialogs share, e.g. {@code common_system_dialog_file_picker}. */
    public static final String COMMON_PREFIX = "common_system_dialog_";

    /** The result action Betta returns for a dropped dialog, so a requester stops waiting. */
    public static final String DROPPED_ACTION = "cancel";

    public enum Disposition { KEEP, DROP }

    /**
     * Betta's disposition for a common dialog id (with or without the
     * {@link #COMMON_PREFIX}). An unknown id is kept — a dialog Betta doesn't
     * recognise is still worth showing rather than silently cancelling; only
     * the explicit account/cloud/enforcement set below is dropped.
     */
    public static Disposition of(String dialogId) {
        if (dialogId == null) return Disposition.KEEP;
        String name = dialogId.startsWith(COMMON_PREFIX)
                ? dialogId.substring(COMMON_PREFIX.length())
                : dialogId;
        if (name.contains("mvan")                       // Meta account age limits
                || name.startsWith("physical_tracked_keyboard")  // Quest 2+ tracked keyboards
                || name.equals("app_launch_blocked_cloud_storage")  // Meta cloud saves
                || name.equals("integrity_launch_restricted")       // account enforcement
                || name.startsWith("abuse_report_error")
                || name.equals("facebook_block")
                || name.equals("messenger_integrity")
                || name.equals("livestream_setting")                // Meta livestreaming
                || name.equals("enterprise_cast_to_browser_pin")) { // business
            return Disposition.DROP;
        }
        return Disposition.KEEP;
    }

    /** Whether Betta drops this dialog (and answers it with {@link #DROPPED_ACTION}). */
    public static boolean isDropped(String dialogId) {
        return of(dialogId) == Disposition.DROP;
    }
}
