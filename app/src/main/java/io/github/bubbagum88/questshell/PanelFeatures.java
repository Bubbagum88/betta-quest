package io.github.bubbagum88.questshell;

import io.github.bubbagum88.questshell.contextmenu.ContextMenuFeature;
import io.github.bubbagum88.questshell.core.ShellFeature;
import io.github.bubbagum88.questshell.destination.DestinationFeature;
import io.github.bubbagum88.questshell.dialogs.DialogFeature;
import io.github.bubbagum88.questshell.library.LibraryFeature;
import io.github.bubbagum88.questshell.files.FilesFeature;
import io.github.bubbagum88.questshell.notifications.NotificationsFeature;
import io.github.bubbagum88.questshell.profile.ProfileFeature;
import io.github.bubbagum88.questshell.quicksettings.QuickSettingsFeature;
import io.github.bubbagum88.questshell.settings.SettingsFeature;
import io.github.bubbagum88.questshell.sharing.SharingFeature;

import java.util.Collections;
import java.util.List;

/**
 * What each SystemUX panel shows when Betta stands in for it (systemux
 * flavor): the Settings panel Betta's settings, Quick Settings Betta's quick
 * settings, Notifications the notifications list (spec 13), the Library
 * the app library (spec 15). The bar keeps Betta's whole
 * screen for now, so betta mode still has a way to every screen. Every other panel shows its
 * own screen: its name and what it will hold ({@link PanelNote}) until it is
 * rebuilt from its spec. {@link #none()} (hidden #main) is kept for a panel
 * that must never draw.
 */
public final class PanelFeatures {
    private PanelFeatures() {}

    public static List<ShellFeature> all() {
        return Features.create();
    }

    public static List<ShellFeature> dock() {
        return Collections.singletonList(new DockBar());
    }

    public static List<ShellFeature> settings() {
        return Collections.singletonList(new SettingsFeature());
    }

    /** The controller settings panel (spec 21): Settings at its button remapping. */
    public static List<ShellFeature> controllerSettings() {
        return Collections.singletonList(new SettingsFeature("controllers/mapping"));
    }

    public static List<ShellFeature> quickSettings() {
        return Collections.singletonList(new QuickSettingsFeature());
    }

    /** The Library panel (spec 15). No toast slot: the bar shows toasts. */
    public static List<ShellFeature> library() {
        return Collections.singletonList(new LibraryFeature());
    }

    /** The notifications panel: the full list. No toast slot: the bar shows toasts. */
    public static List<ShellFeature> notifications() {
        return Collections.singletonList(new NotificationsFeature(false));
    }

    /** The profile panel (spec 16): the local, account-free identity. */
    public static List<ShellFeature> profile() {
        return Collections.singletonList(new ProfileFeature());
    }

    /** The files panel (spec 22): the headset's own screenshots and recordings. */
    public static List<ShellFeature> files() {
        return Collections.singletonList(new FilesFeature());
    }

    /** The sharing panel (spec 22): take a photo, record a video. */
    public static List<ShellFeature> sharing() {
        return Collections.singletonList(new SharingFeature());
    }

    /** The destination panel (spec 19): UI that shows while running an app. */
    public static List<ShellFeature> destinationUi() {
        return Collections.singletonList(new DestinationFeature());
    }

    /** System dialogs (spec 18). */
    public static List<ShellFeature> dialog() {
        return Collections.singletonList(new DialogFeature());
    }

    public static List<ShellFeature> appMenu() {
        return Collections.singletonList(new ContextMenuFeature());
    }

    /** A panel not rebuilt yet: its name and what it will hold. */
    public static List<ShellFeature> note(String title, String note) {
        return Collections.singletonList(new PanelNote(title, note));
    }

    public static List<ShellFeature> none() {
        return Collections.emptyList();
    }
}
