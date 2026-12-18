package io.github.bubbagum88.questshell.service.library;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.FeatureInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.Log;

import java.io.File;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import io.github.bubbagum88.questshell.core.services.Library;

/**
 * Betta's app library (stream 5, docs/SERVICE-LIBRARY.md): the installed,
 * launchable apps from Android's package manager, kept in memory and rebuilt
 * when a package is added, removed, changed or replaced. No store, account
 * or Meta server, ever. {@link LibraryProvider} serves it with stock's column
 * names. Log tag {@code BettaLibrary}.
 */
public final class LibraryService implements Library {
    static final String TAG = "BettaLibrary";
    /** Root or system only: logs every row. */
    public static final String ACTION_DUMP = "io.github.bubbagum88.betta.action.LIBRARY_DUMP";
    /** Package broadcasts often come in bursts (an update is removed + added); one rebuild. */
    private static final long REBUILD_DELAY_MS = 300;

    private static volatile LibraryService instance;

    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Handler worker;
    private final CopyOnWriteArrayList<Runnable> listeners = new CopyOnWriteArrayList<>();
    private final Runnable rebuild = this::rebuild;
    private volatile List<App> apps = Collections.emptyList();
    private volatile Map<String, App> byPackage = Collections.emptyMap();

    public static synchronized void start(Context context) {
        if (instance != null) return;
        instance = new LibraryService(context.getApplicationContext());
    }

    /** The running service, or null (the provider answers empty then). */
    static LibraryService get() {
        return instance;
    }

    private LibraryService(Context context) {
        this.context = context;
        HandlerThread thread = new HandlerThread("BettaLibrary");
        thread.start();
        worker = new Handler(thread.getLooper());

        IntentFilter packages = new IntentFilter();
        packages.addAction(Intent.ACTION_PACKAGE_ADDED);
        packages.addAction(Intent.ACTION_PACKAGE_REMOVED);
        packages.addAction(Intent.ACTION_PACKAGE_CHANGED);
        packages.addAction(Intent.ACTION_PACKAGE_REPLACED);
        packages.addDataScheme("package");
        context.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                Log.i(TAG, i.getAction() + " " + i.getData());
                worker.removeCallbacks(rebuild);
                worker.postDelayed(rebuild, REBUILD_DELAY_MS);
            }
        }, packages, null, worker);
        context.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) { dump(); }
        }, new IntentFilter(ACTION_DUMP), "android.permission.INTERNAL_SYSTEM_WINDOW", worker);

        Library.Holder.set(this);
        worker.post(rebuild);
    }

    private void rebuild() {
        long t0 = System.nanoTime();
        PackageManager pm = context.getPackageManager();
        String self = context.getPackageName();
        List<App> list = new ArrayList<>();
        Map<String, App> map = new HashMap<>();
        for (PackageInfo pkg : pm.getInstalledPackages(
                PackageManager.GET_META_DATA | PackageManager.GET_CONFIGURATIONS)) {
            App app = read(pm, pkg, self);
            if (app == null) continue;
            list.add(app);
            map.put(app.packageName, app);
        }
        Collator collator = Collator.getInstance();
        list.sort((a, b) -> collator.compare(a.name, b.name));
        apps = Collections.unmodifiableList(list);
        byPackage = map;
        Log.i(TAG, "built " + list.size() + " apps in " + (System.nanoTime() - t0) / 1_000_000 + " ms");
        context.getContentResolver().notifyChange(LibraryProvider.uri(context), null);
        main.post(() -> { for (Runnable r : listeners) r.run(); });
    }

    private static App read(PackageManager pm, PackageInfo pkg, String self) {
        ApplicationInfo info = pkg.applicationInfo;
        if (info == null) return null;
        String name = info.packageName;
        boolean hasLauncher = pm.getLaunchIntentForPackage(name) != null;
        boolean hasVrActivity = !pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN)
                .addCategory(LibraryRules.CATEGORY_VR).setPackage(name), 0).isEmpty();
        if (!LibraryRules.listed(info.enabled, name.equals(self), hasLauncher, hasVrActivity)) return null;
        boolean vr = hasVrActivity || (info.metaData != null
                && LibraryRules.gearVrMode(info.metaData.getString(LibraryRules.GEAR_VR_MODE)));
        Boolean headtracking = null;
        if (pkg.reqFeatures != null) {
            for (FeatureInfo f : pkg.reqFeatures) {
                if (LibraryRules.FEATURE_HEADTRACKING.equals(f.name)) {
                    headtracking = (f.flags & FeatureInfo.FLAG_REQUIRED) != 0;
                }
            }
        }
        boolean system = (info.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                && (info.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0;
        String installer;
        try {
            installer = pm.getInstallerPackageName(name);
        } catch (IllegalArgumentException e) {
            return null;   // removed while we were reading the list
        }
        return new App(name, pm.getApplicationLabel(info).toString(), pkg.getLongVersionCode(),
                pkg.versionName, new File(info.sourceDir).length(), LibraryRules.platform(vr),
                LibraryRules.headTracking(vr, headtracking), vr, system, installer,
                pkg.firstInstallTime, pkg.lastUpdateTime);
    }

    private void dump() {
        Log.i(TAG, "dump: " + apps.size() + " apps");
        for (App a : apps) {
            Log.i(TAG, a.packageName + " \"" + a.name + "\" v" + a.versionCode + " " + a.platform
                    + " " + a.headTracking + (a.system ? " system" : "") + " installer=" + a.installer);
        }
    }

    @Override public List<App> apps() { return apps; }

    @Override public App app(String packageName) { return byPackage.get(packageName); }

    @Override public void watch(Runnable listener) { listeners.add(listener); }

    @Override public void unwatch(Runnable listener) { listeners.remove(listener); }
}
