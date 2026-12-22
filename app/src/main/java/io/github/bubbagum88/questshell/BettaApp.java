package io.github.bubbagum88.questshell;

import android.app.Application;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;

import io.github.bubbagum88.questshell.service.alerts.AlertService;
import io.github.bubbagum88.questshell.service.applock.AppLockService;
import io.github.bubbagum88.questshell.service.library.LibraryService;
import io.github.bubbagum88.questshell.service.settingsstore.SettingsStoreService;

public final class BettaApp extends Application {
    /** Meta's alert service; while it is installed and enabled it owns these alerts. */
    private static final String META_ALERTS = "com.oculus.vralertservice";

    @Override
    public void onCreate() {
        super.onCreate();
        // System services run once, in the main process only.
        if (getPackageName().equals(Application.getProcessName())) {
            // Off while Meta's alert service is there: both would answer the same
            // broadcasts and the user would get two alerts for one event.
            if (!metaAlertsActive()) AlertService.start(this);
            LibraryService.start(this);
            SettingsStoreService.start(this);
            AppLockService.start(this);         // after the store: its keys live there
        }
    }

    private boolean metaAlertsActive() {
        try {
            ApplicationInfo info = getPackageManager().getApplicationInfo(META_ALERTS, 0);
            return info.enabled;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }
}
