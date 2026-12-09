package io.github.bubbagum88.questshell.core;

import android.app.ActivityManager;
import android.app.ActivityManagerHidden;
import android.app.IProcessObserver;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.RemoteException;
import android.util.Log;

import java.util.List;

/** Reads and watches the foreground activity package. */
// manually implements com.oculus.os.ActivityManagerUtils from the Oculus System Services
public final class ForegroundApp {
    private static final String TAG = "Betta/ForegroundApp";
    private ForegroundApp() {}

    public static String current(Context context) {
        ActivityManager am = context.getSystemService(ActivityManager.class);
        if (am == null) return null;
        @SuppressWarnings("deprecation")
        List<ActivityManager.RunningTaskInfo> tasks = am.getRunningTasks(1);
        if (tasks == null || tasks.isEmpty() || tasks.get(0).topActivity == null) return null;
        return tasks.get(0).topActivity.getPackageName();
    }

    public static Runnable watch(Runnable onChange) {
        Handler main = new Handler(Looper.getMainLooper());
        IProcessObserver observer = new IProcessObserver.Stub() {
            @Override
            public void onForegroundActivitiesChanged(int pid, int uid, boolean fg) {
                main.post(onChange);
            }
            @Override public void onForegroundServicesChanged(int pid, int uid, int serviceTypes) {}
            @Override public void onProcessDied(int pid, int uid) {}
        };
        try {
            ActivityManagerHidden.getService().registerProcessObserver(observer);
            return () -> {
                try {
                    ActivityManagerHidden.getService().unregisterProcessObserver(observer);
                } catch (RemoteException e) {
                    Log.e(TAG, "unregisterProcessObserver failed", e);
                }
            };
        } catch (RemoteException e) {
            Log.e(TAG, "registerProcessObserver failed", e);
            return null;
        }
    }
}
