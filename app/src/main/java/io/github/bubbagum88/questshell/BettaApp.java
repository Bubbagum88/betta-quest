package io.github.bubbagum88.questshell;

import android.app.Application;

import io.github.bubbagum88.questshell.core.AppLock;
import io.github.bubbagum88.questshell.service.alerts.AlertService;
import io.github.bubbagum88.questshell.service.applock.AppLockService;
import io.github.bubbagum88.questshell.service.library.LibraryService;
import io.github.bubbagum88.questshell.service.quicksettings.QuickSettingsService;
import io.github.bubbagum88.questshell.service.settingsstore.SettingsStoreService;

public final class BettaApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        AppLock.setPrompt(new DeviceLock());
        // System services run once, in the main process only (docs/PROCESSES.md:
        // the flat screen may get a process of its own).
        if (getPackageName().equals(Application.getProcessName())) {
            AlertService.start(this);
            SettingsStoreService.start(this);
            QuickSettingsService.start(this);   // after the store: its keys live there
            LibraryService.start(this);
            AppLockService.start(this);         // after the store too
        }
    }
}
