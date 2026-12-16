package io.github.bubbagum88.questshell;

import android.app.Activity;
import android.content.Context;
import android.view.View;

import io.github.bubbagum88.betta.home.HomeRenderer;
import io.github.bubbagum88.betta.home.PanelContent;
import io.github.bubbagum88.questshell.core.Route;
import io.github.bubbagum88.questshell.core.ShellDestination;
import io.github.bubbagum88.questshell.core.ShellDispatcher;
import io.github.bubbagum88.questshell.core.ShellFeature;
import io.github.bubbagum88.questshell.core.ShellNav;
import io.github.bubbagum88.questshell.core.ShellScreen;
import io.github.bubbagum88.questshell.core.SystemDialog;
import io.github.bubbagum88.questshell.dock.DockFeature;
import io.github.bubbagum88.questshell.library.LibraryFeature;
import io.github.bubbagum88.questshell.notifications.NotificationsFeature;
import io.github.bubbagum88.questshell.notifications.ToastFeature;
import io.github.bubbagum88.questshell.profile.ProfileFeature;
import io.github.bubbagum88.questshell.quicksettings.QuickSettingsFeature;
import io.github.bubbagum88.questshell.settings.SettingsFeature;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/**
 * Stock Betta's arrangement on Betta Home (the same split the systemux flavor
 * gets from VrShell): the Library on the main panel, the dock as its own panel
 * under it, and Settings, Quick settings, Notifications and Profile each on a
 * panel of their own, opened from the dock and closed from their control bar.
 * Same feature classes as main's screens; only where each one is shown differs.
 * Used with the default (Stacked) layout; the other layouts keep everything on
 * the one panel (they draw their own dock).
 */
final class HomeScreens {
    private final Context ui;
    private final Activity activity;
    private final HomeRenderer renderer;
    private final Consumer<String> router;

    HomeScreens(Context ui, Activity activity, HomeRenderer renderer) {
        this.ui = ui;
        this.activity = activity;
        this.renderer = renderer;
        this.router = new ShellDispatcher(new Nav())::dispatch;
    }

    /** The main panel: the Library (and the toast slot), nothing else. */
    PanelContent library(Context ui, ShellFeature... extra) {
        return content(ui, Arrays.asList(new ToastFeature(), new LibraryFeature()), "");
    }

    /** The dock panel: the dock bar alone, on a clear background so only the bar shows. */
    PanelContent dock(Context ui) {
        PanelContent c = content(ui, Collections.singletonList(new DockFeature()), "");
        c.view().setBackgroundColor(android.graphics.Color.TRANSPARENT);
        return c;
    }

    /** One Betta screen for a panel of its own. */
    private PanelContent screen(Context ui, ShellFeature feature, String link) {
        return content(ui, Collections.singletonList(feature), link);
    }

    private PanelContent content(Context ui, List<ShellFeature> features, String link) {
        ShellScreen screen = new ShellScreen(ui, ui, features);
        screen.setRouter(router);
        screen.setCommandSender(commands -> {
            for (String command : commands) {
                if ("resetShellCenter".equals(command)) renderer.recenter();
            }
        });
        if (!link.isEmpty()) screen.onLink(link);
        return new PanelContent() {
            @Override public View view() { return screen.view(); }
            @Override public void onShow() { screen.onShow(); }
            @Override public void onHide() { screen.onHide(); }
            @Override public void destroy() { screen.destroy(); }
        };
    }

    /** The router the main panel hands links to (also registered for the shell launch broadcast). */
    Consumer<String> router() { return router; }

    private final class Nav implements ShellNav {
        private final ShellNavHost base = new ShellNavHost(ui, ui, null);

        @Override public void openScreen(ShellDestination destination, Route route) {
            ShellFeature feature;
            String title;
            int w = 1024, h = 640;
            switch (destination) {
                case SETTINGS: feature = new SettingsFeature(); title = "Settings"; w = 1100; h = 700; break;
                case QUICK_SETTINGS: feature = new QuickSettingsFeature(); title = "Quick settings"; w = 700; h = 600; break;
                case NOTIFICATIONS: feature = new NotificationsFeature(true); title = "Notifications"; w = 640; h = 640; break;
                case PROFILE: feature = new ProfileFeature(); title = "Profile"; w = 640; h = 560; break;
                default:
                    base.openScreen(destination, route);   // Library/Home: already here; the rest: Meta's
                    return;
            }
            final String link = route.raw();
            final ShellFeature f = feature;
            renderer.toggleScreen(destination.destination(), title, w, h,
                    (panelUi, act) -> screen(panelUi, f, link));
        }

        @Override public void showDialog(SystemDialog dialog) { base.showDialog(dialog); }
        @Override public void launchApp(Route route) { base.launchApp(route); }
        @Override public void handToMeta(Route route) { base.handToMeta(route); }
    }
}
