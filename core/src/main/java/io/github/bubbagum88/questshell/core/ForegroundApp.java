package io.github.bubbagum88.questshell.core;

import android.app.ActivityManager;
import android.app.ActivityManagerHidden;
import android.app.IProcessObserver;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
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

    /** A binder call into the activity manager. */
    interface Call { void run() throws Exception; }

    /**
     * Runs {@code call} and returns what it threw (a RemoteException, the
     * SecurityException an app uid gets for a signature-level permission, or
     * anything else the hidden API throws), or null when it worked. Never throws.
     */
    static Throwable tryCall(Call call) {
        try {
            call.run();
            return null;
        } catch (Throwable t) {
            return t;
        }
    }

    /**
     * Calls {@code onChange} on the main thread whenever the foreground activity changes.
     * Returns the stop action, or null when the system refuses the observer (then nothing
     * is watched). Never throws.
     */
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
        Throwable failed = tryCall(() -> ActivityManagerHidden.getService().registerProcessObserver(observer));
        if (failed != null) {
            // On Lineage Betta is an ordinary app uid: registerProcessObserver needs
            // SET_ACTIVITY_WATCHER (signature level), so the system refuses it with a
            // SecurityException. Without the observer there is no live foreground
            // tracking; callers still read current() when they show.
            Log.w(TAG, "registerProcessObserver refused; no foreground tracking: " + failed);
            return null;
        }
        return () -> {
            Throwable e = tryCall(() -> ActivityManagerHidden.getService().unregisterProcessObserver(observer));
            if (e != null) Log.e(TAG, "unregisterProcessObserver failed", e);
        };
    }
}
