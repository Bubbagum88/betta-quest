package io.github.bubbagum88.questshell;

import io.github.bubbagum88.questshell.core.ShellFeature;
import io.github.bubbagum88.questshell.dock.DockFeature;
import io.github.bubbagum88.questshell.library.LibraryFeature;
import io.github.bubbagum88.questshell.notifications.NotificationsFeature;
import io.github.bubbagum88.questshell.notifications.ToastFeature;
import io.github.bubbagum88.questshell.quicksettings.QuickSettingsFeature;
import io.github.bubbagum88.questshell.settings.SettingsFeature;

import java.util.Arrays;
import java.util.List;

/**
 * The features in this build, top to bottom. To add one: its module in
 * settings.gradle, a line in app/build.gradle, and a line here.
 */
final class Features {
    private Features() {}

    static List<ShellFeature> create() {
        return Arrays.asList(
                new ToastFeature(),
                new QuickSettingsFeature(),
                new NotificationsFeature(true),
                new SettingsFeature(),
                new DockFeature(),
                new LibraryFeature());
    }
}
