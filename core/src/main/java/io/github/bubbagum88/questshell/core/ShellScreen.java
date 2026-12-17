package io.github.bubbagum88.questshell.core;

import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Betta's screen: the features stacked top to bottom, fed the app list. The
 * same screen is shown in Betta's 2D window ({@code MainActivity}), as a
 * VrShell panel ({@code PanelActivity}) and on Betta Home's panel.
 *
 * <p>Two contexts, because on Betta Home they differ: {@code ui} is where the
 * views (and their dialogs) live, {@code launcher} starts apps, so they open
 * on the headset's main display and not inside Home's private panel display.
 * In a plain activity both are the activity.
 */
public final class ShellScreen implements ShellHost {
    private final Context ui;
    private final Context launcher;
    private final List<ShellFeature> features;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Pins pins;
    private final Recents recents;
    private final AppCustom custom;
    private List<AppEntry> apps = new ArrayList<>();
    private View view;
    private int loadGeneration;
    private boolean shown, destroyed;
    private Consumer<String> router;
    private boolean opensInPlace;
    private Consumer<Slot> slotSelector;
    private Consumer<AppEntry> appLauncher;
    private BiConsumer<View, ContextMenuHub.Menu> contextMenuHandler;

    private final SharedPreferences pinsPrefs;
    private final SharedPreferences recentsPrefs;
    private final SharedPreferences customPrefs;
    private final SharedPreferences.OnSharedPreferenceChangeListener prefsChanged;

    /** Reloads the apps when one is installed, updated or removed. */
    private final BroadcastReceiver packagesChanged = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
        reload();
        }
    };

    private final Runnable storeChanged = () -> main.post(() -> {
        if (!destroyed && shown) refresh();
    });

    public ShellScreen(Context ui, Context launcher, List<ShellFeature> features) {
        this.ui = ui;
        this.launcher = launcher;
        this.features = features;
        pins = new Pins(launcher);
        recents = new Recents(launcher);
        custom = new AppCustom(launcher);

        pinsPrefs = Storage.prefs(launcher, "pins");
        recentsPrefs = Storage.prefs(launcher, "recents");
        customPrefs = Storage.prefs(launcher, "custom");
        prefsChanged = (prefs, key) -> {
            if (destroyed || !shown) return;
            main.post(() -> {
                if (destroyed || !shown) return;
                if (prefs == customPrefs) {
                    for (AppEntry entry : apps) custom.apply(entry);
                }
                refresh();
            });
        };
    }

    private Consumer<String[]> commandSender;

    public void setCommandSender(Consumer<String[]> commandSender) {
        this.commandSender = commandSender;
    }

    @Override
    public void sendCommand(String... commands) {
        if (commandSender != null) commandSender.accept(commands);
    }

    /** The screen's view, built on first call. */
    public View view() {
        if (view != null) return view;
        view = Layouts.current(ui).build(ui, Themes.current(ui), features, this);
        return view;
    }

    /** The screen is in front: listen for app changes and reload. */
    public void onShow() {
        if (shown || destroyed) return;
        shown = true;
        pinsPrefs.registerOnSharedPreferenceChangeListener(prefsChanged);
        recentsPrefs.registerOnSharedPreferenceChangeListener(prefsChanged);
        customPrefs.registerOnSharedPreferenceChangeListener(prefsChanged);
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_PACKAGE_ADDED);
        filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
        filter.addAction(Intent.ACTION_PACKAGE_CHANGED);
        filter.addDataScheme("package");
        launcher.registerReceiver(packagesChanged, filter);
        Pins.watch(storeChanged);
        AppLock.watch(storeChanged);
        Recents.watch(storeChanged);
        for (ShellFeature feature : features) feature.onShow();
        reload();
    }

    /** The screen left the front: stop listening. */
    public void onHide() {
        if (!shown) return;
        shown = false;
        pinsPrefs.unregisterOnSharedPreferenceChangeListener(prefsChanged);
        recentsPrefs.unregisterOnSharedPreferenceChangeListener(prefsChanged);
        customPrefs.unregisterOnSharedPreferenceChangeListener(prefsChanged);
        launcher.unregisterReceiver(packagesChanged);
        Pins.unwatch(storeChanged);
        AppLock.unwatch(storeChanged);
        Recents.unwatch(storeChanged);
        for (ShellFeature feature : features) feature.onHide();
    }

    public void destroy() {
        onHide();
        destroyed = true;
    }

    /** Reads the package list off the main thread (icons are slow to load). */
    public void reload() {
        final int generation = ++loadGeneration;
        final Context app = launcher.getApplicationContext();
        new Thread(() -> {
            recents.syncFromUsage(app, app.getPackageName());
            List<AppEntry> loaded = Catalog.load(app);
            main.post(() -> {
                if (generation != loadGeneration || destroyed) return;
                apps = loaded;
                refresh();
            });
        }, "catalog").start();
    }

    @Override public Context context() { return ui; }

    @Override public Pins pins() { return pins; }

    @Override public Recents recents() { return recents; }

    @Override public AppCustom custom() { return custom; }

    @Override
    public void launch(AppEntry app) {
        // Spec 57: a locked app starts only after the device lock is entered.
        new AppLock(ui).gate(app, () -> launchNow(app));
    }

    private void launchNow(AppEntry app) {
        if (launchInterceptor != null && launchInterceptor.test(app)) return;
        if (appLauncher != null) {
            appLauncher.accept(app);
            recents.touch(app.packageName);
            refresh();
            return;
        }
        try {
            launcher.startActivity(app.launchIntent);
            recents.touch(app.packageName);
            refresh();
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(ui, "Couldn't open " + app.label + ": " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    public void setContextMenuHandler(java.util.function.BiConsumer<View, ContextMenuHub.Menu> contextMenuHandler) {
        this.contextMenuHandler = contextMenuHandler;
    }

    @Override
    public void showAppMenu(View anchor, AppEntry app) {
        if (contextMenuHandler != null && app != null) {
            ContextMenuHub.showApp(app);
            contextMenuHandler.accept(anchor, ContextMenuHub.current());
            return;
        }
        AppMenu.show(this, anchor, app);
    }

    @Override
    public void showContextMenu(View anchor, ContextMenuHub.Menu menu) {
        if (menu == null) return;
        if (contextMenuHandler != null) {
            ContextMenuHub.show(menu);
            contextMenuHandler.accept(anchor, menu);
            return;
        }
        if (menu.app != null) {
            AppMenu.show(this, anchor, menu.app);
            return;
        }
        String[] labels = new String[menu.items.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = menu.items.get(i).label;
        Dialogs.show(ui, new android.app.AlertDialog.Builder(ui)
                .setTitle(menu.title)
                .setItems(labels, (d, which) -> {
                    Runnable a = menu.items.get(which).action;
                    if (a != null) a.run();
                }));
    }

    @Override
    public void startSystemActivity(Intent intent) {
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            launcher.startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(ui, "Couldn't open that: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    /** Who opens links for {@link #open}: the host's {@code ShellDispatcher}. */
    public void setRouter(Consumer<String> router) {
        this.router = router;
    }

    /**
     * Asked first on every app launch from this screen; true means it handled the tap (Home's
     * dock opens the app's window list when the app already has windows) and nothing launches.
     */
    public void setLaunchInterceptor(java.util.function.Predicate<AppEntry> launchInterceptor) {
        this.launchInterceptor = launchInterceptor;
    }

    private java.util.function.Predicate<AppEntry> launchInterceptor;

    public void setAppLauncher(Consumer<AppEntry> appLauncher) {
        this.appLauncher = appLauncher;
    }

    @Override
    public void open(String link) {
        if (link == null) return;
        if (opensInPlace) {
            Slot slot = ShellDestination.fromRoute(Route.parse(link)).slot();
            if (slot != null) {
                // This screen already holds the surface: bring it forward and
                // let it show the link's page, instead of leaving for another one.
                if (slotSelector != null) slotSelector.accept(slot);
                onLink(link);
                return;
            }
        }
        if (router != null) router.accept(link);
    }

    /**
     * True for a host that shows every surface on this one screen (Betta
     * Home, the flat screen): a link to one of them selects its page here
     * instead of going to the router (Meta's panel or another activity).
     */
    public void setOpensInPlace(boolean inPlace) {
        this.opensInPlace = inPlace;
    }

    @Override
    public void setSlotSelector(Consumer<Slot> selector) {
        this.slotSelector = selector;
    }

    /** The panel was opened for {@code link}: each feature may show part of itself for it. */
    public void onLink(String link) {
        if (link == null) return;
        Route route = Route.parse(link);
        for (ShellFeature feature : features) feature.onLink(route);
    }

    @Override
    public void refresh() {
        for (ShellFeature feature : features) feature.onAppsChanged(apps);
        Theme theme = Themes.current(ui);
        // Daylight is the stock palette, so it needs no recolouring (and must not flatten night mode).
        if (view != null && (Layouts.current(ui).themed() || theme != Themes.DAYLIGHT)) {
            main.post(() -> { if (view != null && !destroyed) ThemeApply.apply(view, theme); });
        }
    }

    public void onCommand(String command) {
        for (ShellFeature feature : features) feature.onCommand(command);
    }
}
