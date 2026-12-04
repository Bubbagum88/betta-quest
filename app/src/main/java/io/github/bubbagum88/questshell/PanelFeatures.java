package io.github.bubbagum88.questshell;

import io.github.bubbagum88.questshell.core.ShellFeature;
import io.github.bubbagum88.questshell.quicksettings.QuickSettingsFeature;
import io.github.bubbagum88.questshell.settings.SettingsFeature;

import java.util.Collections;
import java.util.List;

/**
 * What each SystemUX panel shows when Betta stands in for it (systemux
 * flavor): the Settings panel Betta's settings, Quick Settings Betta's quick
 * settings. The bar and the Library keep Betta's whole screen for now, so
 * betta mode still has a way to every screen. A panel Betta has no screen
 * for yet shows nothing and keeps its #main hidden
 * ({@link PanelService#features()}).
 */
public final class PanelFeatures {
    private PanelFeatures() {}

    public static List<ShellFeature> all() {
        return Features.create();
    }

    public static List<ShellFeature> settings() {
        return Collections.singletonList(new SettingsFeature());
    }

    public static List<ShellFeature> quickSettings() {
        return Collections.singletonList(new QuickSettingsFeature());
    }

    public static List<ShellFeature> none() {
        return Collections.emptyList();
    }
}
