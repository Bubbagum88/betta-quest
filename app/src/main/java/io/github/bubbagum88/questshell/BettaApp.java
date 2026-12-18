package io.github.bubbagum88.questshell;

import android.app.Application;

import io.github.bubbagum88.questshell.service.library.LibraryService;

public final class BettaApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        // System services run once, in the main process only.
        if (getPackageName().equals(Application.getProcessName())) {
            LibraryService.start(this);
        }
    }
}
