package io.github.bubbagum88.questshell;

import android.app.Activity;
import android.content.Context;
import android.view.View;

import io.github.bubbagum88.betta.home.HomeRenderer;
import io.github.bubbagum88.betta.home.PanelContent;
import io.github.bubbagum88.questshell.contextmenu.ContextMenuFeature;
import io.github.bubbagum88.questshell.core.GuardianRequest;
import io.github.bubbagum88.questshell.core.Route;
import io.github.bubbagum88.questshell.core.ShellDestination;
import io.github.bubbagum88.questshell.core.ShellDispatcher;
import io.github.bubbagum88.questshell.core.ShellFeature;
import io.github.bubbagum88.questshell.core.ShellNav;
import io.github.bubbagum88.questshell.core.ShellScreen;
import io.github.bubbagum88.questshell.core.SystemDialog;
import io.github.bubbagum88.questshell.dialogs.DialogFeature;
import io.github.bubbagum88.questshell.library.LibraryFeature;
import io.github.bubbagum88.questshell.notifications.NotificationsFeature;
import io.github.bubbagum88.questshell.notifications.ToastFeature;
import io.github.bubbagum88.questshell.profile.ProfileFeature;
import io.github.bubbagum88.questshell.quicksettings.QuickSettingsFeature;
import io.github.bubbagum88.questshell.settings.SettingsFeature;
import io.github.bubbagum88.questshell.sharing.SharingFeature;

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
 * Home's only arrangement (the old one-panel layouts were removed from Home).
 */
final class HomeScreens {
    private final Context ui;
    private final Activity activity;
    private final HomeRenderer renderer;
    private final Consumer<String> router;
    /** The main panel's context and view: the app menu card always opens there (the dock panel is too short for it). */
    private Context libraryUi;
    private View libraryRoot;
    private android.widget.PopupWindow menu;

    HomeScreens(Context ui, Activity activity, HomeRenderer renderer) {
        this.ui = ui;
        this.activity = activity;
        this.renderer = renderer;
        this.router = new ShellDispatcher(new Nav())::dispatch;
        loadBoundary();
    }

    /** The main panel: the Library (and the toast slot). The dock is its own bar panel. */
    PanelContent library(Context ui) {
        libraryUi = ui;
        PanelContent c = content(ui, Arrays.asList(new ToastFeature(), new LibraryFeature()), "");
        libraryRoot = c.view();
        return c;
    }

    /**
     * The dock panel: the dock bar alone, with no "Dock" heading (the stock dock
     * panel has none) on the stock panel background.
     */
    PanelContent dock(Context ui) {
        // Main's DockBar, as the systemux flavor shows on VrShell's bar layer: the bar is the
        // whole panel (no padding, no panel background; the bar draws its own rounded fill).
        // A bar tile whose app already has windows opens the app's window list (stock's app menu).
        PanelContent c = content(ui, Collections.singletonList(new Untitled(new DockBar(true).setDragHost(
                (icon, removable, end) -> renderer.startBarDrag(icon, removable, end::accept)), true)), "",
                app -> renderer.showAppWindows(app.packageName));
        c.view().setPadding(0, 0, 0, 0);
        c.view().setBackgroundColor(android.graphics.Color.TRANSPARENT);
        return c;
    }

    /** A feature shown without the Stacked layout's heading. */
    private static final class Untitled implements ShellFeature {
        private final ShellFeature f;
        private final boolean fills;
        /** @param fills whether it takes the leftover height (false: its own height, as the bar) */
        Untitled(ShellFeature f, boolean fills) { this.f = f; this.fills = fills; }
        @Override public String title() { return ""; }
        @Override public io.github.bubbagum88.questshell.core.Slot slot() { return f.slot(); }
        @Override public boolean fillsSpace() { return fills; }
        @Override public View createView(io.github.bubbagum88.questshell.core.ShellHost host,
                                         android.view.ViewGroup parent) { return f.createView(host, parent); }
        @Override public void onAppsChanged(List<io.github.bubbagum88.questshell.core.AppEntry> apps) { f.onAppsChanged(apps); }
        @Override public void onShow() { f.onShow(); }
        @Override public void onHide() { f.onHide(); }
        @Override public void onLink(Route route) { f.onLink(route); }
        @Override public void onCommand(String command) { f.onCommand(command); }
    }

    /** One Betta screen for a panel of its own. */
    private PanelContent screen(Context ui, ShellFeature feature, String link) {
        return content(ui, Collections.singletonList(feature), link);
    }

    private PanelContent content(Context ui, List<ShellFeature> features, String link) {
        return content(ui, features, link, null);
    }

    private PanelContent content(Context ui, List<ShellFeature> features, String link,
                                 java.util.function.Predicate<io.github.bubbagum88.questshell.core.AppEntry> interceptor) {
        ShellScreen screen = new ShellScreen(ui, ui, features);
        if (interceptor != null) screen.setLaunchInterceptor(interceptor);
        screen.setRouter(router);
        screen.setCommandSender(commands -> {
            for (String command : commands) {
                if ("resetShellCenter".equals(command)) renderer.recenter();
            }
        });
        screen.setContextMenuHandler((anchor, m) -> showMenuCard());
        if (!link.isEmpty()) screen.onLink(link);
        return new PanelContent() {
            @Override public View view() { return screen.view(); }
            @Override public void onShow() { screen.onShow(); }
            @Override public void onHide() { screen.onHide(); }
            @Override public void destroy() { screen.destroy(); }
        };
    }

    /**
     * Stock Betta's app menu card (Open, Pin to dock, Rename, Hide, App info,
     * Uninstall, Close): the ContextMenuFeature, as the systemux flavor shows
     * it on a VrShell layer, here in a popup over the Library panel.
     */
    private void showMenuCard() {
        if (libraryUi == null || libraryRoot == null) return;
        hideMenuCard();
        float d = libraryUi.getResources().getDisplayMetrics().density;
        ShellScreen card = new ShellScreen(libraryUi, libraryUi,
                Collections.singletonList(new ContextMenuFeature()));
        card.setRouter(router);
        card.setCommandSender(commands -> {
            for (String command : commands) {
                if ("quitAndHide".equals(command)) libraryRoot.post(this::hideMenuCard);
            }
        });
        View v = card.view();
        card.onShow();
        android.widget.PopupWindow w = new android.widget.PopupWindow(v,
                Math.round(340 * d), Math.round(460 * d), true);
        w.setOutsideTouchable(true);
        w.setElevation(0f);   // the card draws its own rounded background (vr_dock_bg), as on stock
        w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        w.setOnDismissListener(() -> { card.onHide(); card.destroy(); if (menu == w) menu = null; });
        menu = w;
        try {
            w.showAtLocation(libraryRoot, android.view.Gravity.CENTER, 0, 0);
            android.util.Log.i("BettaHomeUi", "app menu card shown");
        } catch (RuntimeException e) {
            android.util.Log.w("BettaHomeUi", "app menu card failed", e);
            menu = null;
        }
    }

    private void hideMenuCard() {
        android.widget.PopupWindow w = menu;
        menu = null;
        if (w != null) w.dismiss();
    }

    /** The key of the one system dialog panel (spec 18: one dialog at a time). */
    private static final String DIALOG_KEY = "system_dialog";
    /**
     * The dialog panel's size in px. Home's panels are 160 dpi, so this is
     * the stock dialog's 384 dp width (quest1-DECOMP, SystemUX v50 dimens);
     * the height is Betta's until the panel can follow its content.
     */
    private static final int DIALOG_W = 384, DIALOG_H = 320;

    /**
     * Shows a system dialog (a {@code systemux://dialog/<name>} route, from Home
     * or the shell launch broadcast) on a panel of its own in front of the
     * main panel, drawn by the same DialogFeature the stock build uses. A new
     * dialog replaces the one showing. The answer closes it; a confirmed
     * dialog that held a launch then runs that launch.
     */
    private void showSystemDialog(SystemDialog dialog) {
        String id = dialog.commonId();
        if (id == null) {
            android.util.Log.i("BettaHomeUi", "dialog with no name, not shown: " + dialog);
            return;
        }
        String json;
        try {
            json = new org.json.JSONObject().put("dialogId", id).put("type", "common").toString();
        } catch (org.json.JSONException e) {
            throw new IllegalStateException(e);
        }
        android.util.Log.i("BettaHomeUi", "dialog show " + dialog);
        renderer.openScreen(DIALOG_KEY, "", DIALOG_W, DIALOG_H, (panelUi, act) -> {
            DialogFeature feature = new DialogFeature();
            ShellScreen screen = new ShellScreen(panelUi, panelUi, Collections.singletonList(feature));
            screen.setRouter(router);
            screen.setCommandSender(commands -> {
                for (String command : commands) onDialogCommand(dialog, command);
            });
            return new PanelContent() {
                @Override public View view() {
                    View v = screen.view();
                    // The host's own name and package stand where VrShell's requester would.
                    feature.onCommand("dialogShow betta " + activity.getPackageName() + " home " + json);
                    return v;
                }
                @Override public void onShow() { screen.onShow(); }
                @Override public void onHide() { screen.onHide(); }
                @Override public void destroy() { screen.destroy(); }
            };
        }, false);
    }

    /** A command from the dialog panel: its result, or a request to close. */
    private void onDialogCommand(SystemDialog dialog, String command) {
        android.util.Log.i("BettaHomeUi", "dialog command " + command);
        if (command.startsWith("systemDialogResult ")) {
            String action = "";
            boolean autoClose = true;
            try {
                org.json.JSONObject r = new org.json.JSONObject(command.substring("systemDialogResult ".length()));
                action = r.optString("action", "");
                autoClose = r.optBoolean("autoClose", true);
            } catch (org.json.JSONException e) {
                android.util.Log.w("BettaHomeUi", "dialog result unreadable: " + command);
            }
            if (!autoClose) return;   // a checkbox, switch or list change: the dialog stays up
            renderer.closeScreen(DIALOG_KEY);
            if (dialog.hasPendingLaunch() && "continue".equals(action)) {
                android.util.Log.i("BettaHomeUi", "dialog confirmed, running " + dialog.pendingLaunch().raw());
                router.accept(dialog.pendingLaunch().raw());
            }
        } else if ("quitAndHide".equals(command)) {
            renderer.closeScreen(DIALOG_KEY);
        }
    }

    /** The router the main panel hands links to (also registered for the shell launch broadcast). */
    Consumer<String> router() { return router; }

    /** Meta's Guardian app (absent on Lineage). */
    private static final String META_GUARDIAN = "com.oculus.guardian";
    /** The system dialog's 384 dp width plus room for the longer step texts. */
    private static final int GUARDIAN_W = 480, GUARDIAN_H = 300;

    /** Draw the boundary Monado reports (or clear it when there is none). */
    private void drawBoundary(io.github.bubbagum88.questshell.core.Playspace.Status s) {
        if (s == null) return;
        renderer.setBoundary(s.boundaryX, s.boundaryZ);
    }

    /**
     * Lineage only (no Meta Guardian): draw the boundary Monado already
     * keeps from this boot, read once when Home starts. Off the main thread.
     */
    private void loadBoundary() {
        if (installed(META_GUARDIAN)) return;
        Context app = ui.getApplicationContext();
        new Thread(() -> {
            String status = io.github.bubbagum88.questshell.core.Helper.request(app, "get playspace");
            if (status == null || !status.startsWith("ok ")) return;   // no Monado playspace on this image
            drawBoundary(io.github.bubbagum88.questshell.core.Playspace.parse(status.substring(3).replace('|', '\n')));
        }, "betta-boundary").start();
    }

    /** Lineage: send a Playspace line (clear-history) and redraw from Monado's status. Off the main thread. */
    private void clearBoundary(String line) {
        Context app = ui.getApplicationContext();
        new Thread(() -> {
            io.github.bubbagum88.questshell.core.Helper.request(app, "playspace " + line);
            String status = io.github.bubbagum88.questshell.core.Helper.request(app, "get playspace");
            if (status == null || !status.startsWith("ok ")) return;
            drawBoundary(io.github.bubbagum88.questshell.core.Playspace.parse(status.substring(3).replace('|', '\n')));
        }, "betta-boundary-clear").start();
    }

    private boolean installed(String pkg) {
        try {
            ui.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private final class Nav implements ShellNav {
        private final ShellNavHost base = new ShellNavHost(ui, ui);

        @Override public void openScreen(ShellDestination destination, Route route) {
            ShellFeature feature;
            String title;
            int w = 1024, h = 640;
            switch (destination) {
                case SETTINGS: feature = new SettingsFeature(); title = "Settings"; w = 1100; h = 700; break;
                case QUICK_SETTINGS: feature = new QuickSettingsFeature(); title = "Quick settings"; w = 800; h = 500; break;   // stock 800 x 500 (spec 59)
                case NOTIFICATIONS: feature = new NotificationsFeature(true); title = "Notifications"; w = 800; h = 500; break;   // stock 800 x 500 (spec 59)
                case PROFILE: feature = new ProfileFeature(); title = "Profile"; w = 800; h = 500; break;   // stock 800 x 500 (spec 59)
                // Four 176 dp thumbnails with 16 dp gaps plus 24 dp padding (stock sharing panel).
                case SHARING: feature = new SharingFeature(); title = "Sharing"; w = 800; h = 560; break;
                default:
                    base.openScreen(destination, route);   // Library/Home: already here; the rest: Meta's
                    return;
            }
            final String link = route.raw();
            final ShellFeature f = feature;
            renderer.toggleScreen(destination.destination(), title, w, h,
                    (panelUi, act) -> screen(panelUi, f, link));
        }

        @Override public void showDialog(SystemDialog dialog) { showSystemDialog(dialog); }
        @Override public void launchApp(Route route) { base.launchApp(route); }
        @Override public void handToMeta(Route route) {
            // Guardian routes go to Meta's Guardian where it exists; on
            // Lineage there is none, so Home opens Betta's play-area setup
            // (Monado keeps the floor and boundary, docs/PLAYSPACE-LINEAGE.md).
            if (route.kind() == Route.Kind.GUARDIAN && !installed(META_GUARDIAN)) {
                // Only words that start a setup Betta can do open the panel
                // (GuardianRequest); update_state and the stationary/scene
                // words used to open it too.
                GuardianRequest.Action a = GuardianRequest.of(route);
                if (!GuardianRequest.lineageNow(a) || !GuardianRequest.startsSetup(a)) {
                    String line = GuardianRequest.playspaceLine(a);
                    if (line != null) clearBoundary(line);
                    else android.util.Log.i("BettaHome", "guardian route ignored on Lineage: " + route.raw());
                    return;
                }
                renderer.toggleScreen("guardian", "Play area", GUARDIAN_W, GUARDIAN_H,
                        (panelUi, act) -> screen(panelUi, new GuardianSetupFeature(renderer::stageGrip, HomeScreens.this::drawBoundary), route.raw()));
                return;
            }
            base.handToMeta(route);
        }
    }
}
