package io.github.bubbagum88.questshell;

import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;

import io.github.bubbagum88.questshell.core.AppLock;

/** Asks for the device lock through Android's own credential screen (spec 57). */
final class DeviceLock implements AppLock.Prompt {
    @Override
    public boolean deviceLockSet(Context context) {
        KeyguardManager km = context.getSystemService(KeyguardManager.class);
        return km != null && km.isDeviceSecure();
    }

    @Override
    public void ask(Context context, String title, Runnable confirmed) {
        UnlockActivity.pending = confirmed;
        context.startActivity(new Intent(context, UnlockActivity.class)
                .putExtra(UnlockActivity.EXTRA_TITLE, title)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
}
