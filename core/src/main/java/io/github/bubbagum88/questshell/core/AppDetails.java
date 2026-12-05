package io.github.bubbagum88.questshell.core;

import android.app.usage.StorageStats;
import android.app.usage.StorageStatsManager;
import android.content.Context;
import android.os.Process;
import android.os.storage.StorageManager;

/** An app's size on the device, for Settings › Storage. */
public final class AppDetails {
    private AppDetails() {}

    /** App, data and cache bytes, or -1 without usage access. */
    public static long totalBytes(Context context, String pkg) {
        if (!Usage.hasAccess(context)) return -1;
        try {
            StorageStatsManager ssm = (StorageStatsManager) context.getSystemService(Context.STORAGE_STATS_SERVICE);
            StorageStats s = ssm.queryStatsForPackage(StorageManager.UUID_DEFAULT, pkg, Process.myUserHandle());
            return s.getAppBytes() + s.getDataBytes() + s.getCacheBytes();
        } catch (Exception e) {
            return -1;
        }
    }
}
