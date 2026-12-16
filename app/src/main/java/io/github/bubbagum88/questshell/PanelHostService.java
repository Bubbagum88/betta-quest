package io.github.bubbagum88.questshell;

import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Binder;
import android.os.IBinder;
import android.os.RemoteCallbackList;
import android.os.RemoteException;
import android.util.Log;

import io.github.bubbagum88.betta.home.HomeRenderer;
import io.github.bubbagum88.betta.panelhost.IPanelHost;
import io.github.bubbagum88.betta.panelhost.IPanelHostCallback;

import java.util.Arrays;
import java.util.List;

/**
 * What the framework asks when another app is about to open on display 0
 * (docs/PANEL-API.md): give it a window in Betta Home, or say "open it as
 * usual". Only the system may call; everything else is refused.
 */
public final class PanelHostService extends Service {
    private static final String TAG = "BettaPanelHost";
    private static final int SYSTEM_UID = 1000;
    /** How long the framework waits for us; it has its own timeout too. */
    private static final long ANSWER_MS = 120;
    /** Never windowed: the shell itself and the lock screen. */
    private static final List<String> NEVER = Arrays.asList(
            "com.android.systemui", "com.android.keyguard", "com.oculus.systemux", "com.oculus.vrshell");

    private final RemoteCallbackList<IPanelHostCallback> callbacks = new RemoteCallbackList<>();

    private final IPanelHost.Stub binder = new IPanelHost.Stub() {
        @Override public int requestPanel(String pkg, String component, int taskId, int userId) {
            if (!fromSystem()) return -1;
            if (userId != 0) return -1;                   // user 0 only, for now
            if (!mayWindow(PanelHostService.this, pkg)) return -1;
            HomeRenderer home = HomeRenderer.current();
            if (home == null) return -1;                  // Home is not running
            int id = home.requestFrameworkWindow(pkg, component, taskId, ANSWER_MS);
            Log.i(TAG, "requestPanel " + component + " task " + taskId + " -> " + id);
            return id;
        }

        @Override public void onTaskRemoved(int displayId) {
            if (!fromSystem()) return;
            HomeRenderer home = HomeRenderer.current();
            if (home != null) home.closeFrameworkWindow(displayId);
        }

        @Override public void registerCallback(IPanelHostCallback cb) {
            if (fromSystem() && cb != null) callbacks.register(cb);
        }

        @Override public void unregisterCallback(IPanelHostCallback cb) {
            if (fromSystem() && cb != null) callbacks.unregister(cb);
        }
    };

    private static boolean fromSystem() {
        boolean ok = Binder.getCallingUid() == SYSTEM_UID;
        if (!ok) Log.w(TAG, "refused a call from uid " + Binder.getCallingUid());
        return ok;
    }

    /** Whether an app may get a window in Home: not the shell itself, the lock screen, or a home app. */
    static boolean mayWindow(android.content.Context context, String pkg) {
        if (pkg == null || NEVER.contains(pkg) || pkg.equals(context.getPackageName())) return false;
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(pkg);
        List<ResolveInfo> found = context.getPackageManager().queryIntentActivities(home, PackageManager.MATCH_DEFAULT_ONLY);
        return found.isEmpty();
    }

    @Override public void onCreate() {
        super.onCreate();
        HomeRenderer.setPanelClosedListener(displayId -> {
            int n = callbacks.beginBroadcast();
            try {
                for (int i = 0; i < n; i++) {
                    try { callbacks.getBroadcastItem(i).onPanelClosed(displayId); }
                    catch (RemoteException ignored) { }
                }
            } finally {
                callbacks.finishBroadcast();
            }
        });
    }

    @Override public void onDestroy() {
        HomeRenderer.setPanelClosedListener(null);
        callbacks.kill();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return binder; }
}
