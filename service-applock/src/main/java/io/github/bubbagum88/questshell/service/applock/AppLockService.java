package io.github.bubbagum88.questshell.service.applock;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import io.github.bubbagum88.questshell.core.services.AppLocks;
import io.github.bubbagum88.questshell.core.services.Preferences;

/**
 * Betta's app lock state (stream 5, spec 57, docs/SERVICE-APPLOCK.md): stock's
 * three keys in Betta's settings store, so the list survives restarts and any
 * app that reads Meta's names sees it. Needs the settings store started first.
 * Log tag {@code BettaAppLock}.
 */
public final class AppLockService implements AppLocks {
    static final String TAG = "BettaAppLock";
    private static final int USER = Preferences.CURRENT_USER;

    private static AppLockService instance;

    private final Preferences prefs;
    private final String self;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final CopyOnWriteArrayList<Runnable> listeners = new CopyOnWriteArrayList<>();

    public static synchronized void start(Context context) {
        if (instance != null) return;
        Preferences p = Preferences.Holder.get();
        if (p == null) {
            Log.w(TAG, "settings store not running; app lock state off");
            return;
        }
        instance = new AppLockService(p, context.getPackageName());
    }

    private AppLockService(Preferences prefs, String self) {
        this.prefs = prefs;
        this.self = self;
        int took = prefs.declare(AppLockRules.schema());
        prefs.listen(keys -> main.post(this::changed), AppLockRules.LOCKED_APPS, AppLockRules.ENABLED);
        AppLocks.Holder.set(this);
        Log.i(TAG, "started: declared " + took + " keys; locked=" + lockedPackages() + " enabled=" + enabled());
    }

    private void changed() {
        Log.i(TAG, "changed: locked=" + lockedPackages() + " enabled=" + enabled());
        for (Runnable r : listeners) r.run();
    }

    @Override public List<String> lockedPackages() {
        return AppLockRules.parse(prefs.read(AppLockRules.LOCKED_APPS, Preferences.Type.STRING, USER));
    }

    @Override public boolean enabled() {
        return "true".equals(prefs.read(AppLockRules.ENABLED, Preferences.Type.BOOLEAN, USER));
    }

    @Override public boolean isLocked(String packageName, boolean deviceLockSet) {
        return AppLockRules.isLocked(lockedPackages(), enabled(), deviceLockSet, packageName);
    }

    @Override public void setLocked(String packageName, boolean locked) {
        String list = AppLockRules.format(AppLockRules.with(lockedPackages(), packageName, locked));
        Preferences.Result r = prefs.write(self, AppLockRules.LOCKED_APPS, Preferences.Type.STRING, list, USER);
        boolean on = AppLockRules.enabledAfter(enabled(), locked);
        Preferences.Result s = prefs.write(self, AppLockRules.ENABLED, Preferences.Type.BOOLEAN,
                Boolean.toString(on), USER);
        Log.i(TAG, (locked ? "lock " : "unlock ") + packageName + ": list " + r + ", switch " + s);
    }

    @Override public void setLaunching(String packageName) {
        prefs.write(self, AppLockRules.LAUNCHING, Preferences.Type.STRING,
                packageName == null ? "" : packageName, USER);
    }

    @Override public void watch(Runnable listener) { listeners.addIfAbsent(listener); }

    @Override public void unwatch(Runnable listener) { listeners.remove(listener); }
}
