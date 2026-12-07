package io.github.bubbagum88.questshell;

import android.content.Context;

import io.github.bubbagum88.questshell.core.ShellDestination;
import io.github.bubbagum88.questshell.core.ShellDispatcher;
import io.github.bubbagum88.questshell.core.Storage;

import java.util.function.Consumer;

/**
 * Which panel service shows each Betta screen, and the router Betta's
 * screens use to open links. Only the systemux build has the panel services
 * (they live under VrShell's well-known SystemUX names); the plain betta app
 * has none, so there every link goes to Meta's shell.
 */
final class BettaPanels implements ShellNavHost.PanelTargets {
    private static final String PANELAPP = "com.oculus.panelapp.";
    private final boolean systemux;

    BettaPanels(Context context) {
        systemux = Storage.SYSTEMUX_PACKAGE.equals(context.getPackageName());
    }

    @Override
    public String panelService(ShellDestination destination) {
        if (!systemux) return null;
        switch (destination) {
            case LIBRARY: return PANELAPP + "library.LibraryPanelService";
            case QUICK_SETTINGS: return PANELAPP + "quicksettings.QuickSettingsPanelService";
            case SETTINGS: return PANELAPP + "settings.SettingsPanelService";
            case NOTIFICATIONS: return PANELAPP + "notifications.NotificationsPanelService";
            case PROFILE: return PANELAPP + "profile.ProfilePanelService";
            default: return null;   // HOME: no home panel; the rest: Meta's for now
        }
    }

    /** A router for {@code ShellScreen.setRouter}: {@code ui} shows, {@code launcher} starts. */
    static Consumer<String> router(Context ui, Context launcher) {
        ShellDispatcher dispatcher = new ShellDispatcher(
                new ShellNavHost(ui, launcher, new BettaPanels(launcher)));
        return dispatcher::dispatch;
    }
}
