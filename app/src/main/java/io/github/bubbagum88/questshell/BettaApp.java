package io.github.bubbagum88.questshell;

import android.app.Application;

import io.github.bubbagum88.questshell.core.AppLock;

public final class BettaApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        AppLock.setPrompt(new DeviceLock());
    }
}
