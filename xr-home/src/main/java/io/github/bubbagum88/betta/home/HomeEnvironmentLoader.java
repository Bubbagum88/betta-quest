package io.github.bubbagum88.betta.home;

import android.content.Context;
import android.content.pm.PackageManager;
import android.util.Log;

import io.github.bubbagum88.questshell.core.HomeEnvironments;
import io.github.bubbagum88.questshell.core.MetaPreferences;
import io.github.bubbagum88.questshell.core.Root;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Map;

/**
 * Finds the home the user chose (spec 50) and hands its scene file to the
 * native renderer (spec 48). Blocking, so it runs off the render thread;
 * the caller then passes the returned path to {@code nativeSetEnvironment}
 * on the render thread. A copy of the scene is kept in the app's cache, in
 * this Betta's own files, which uninstalling Betta removes.
 */
final class HomeEnvironmentLoader {
    private static final String TAG = "BettaHome";

    private HomeEnvironmentLoader() {}

    /** The path of a readable scene.zip for the chosen home, or null to draw Betta's dome. */
    static String chosenScene(Context context) {
        Root.Result r = Root.run(MetaPreferences.getCommand(
                HomeEnvironments.KEY_SELECTED, HomeEnvironments.KEY_DEFAULT), 15);
        if (!r.ok()) {
            Log.i(TAG, "home choice not readable (no root?): the dome stays");
            return null;
        }
        Map<String, String> v = MetaPreferences.parse(r.output);
        String pkg = HomeEnvironments.activePackage(
                v.get(HomeEnvironments.KEY_SELECTED), v.get(HomeEnvironments.KEY_DEFAULT));
        if (pkg == null || HomeEnvironments.PASSTHROUGH.equals(pkg)) return null;
        try {
            PackageManager pm = context.getPackageManager();
            long start = android.os.SystemClock.elapsedRealtime();
            File out = new File(context.getCacheDir(), "home-scene.zip");
            try (InputStream in = pm.getResourcesForApplication(pkg).getAssets().open("scene.zip");
                 OutputStream os = new FileOutputStream(out)) {
                byte[] buf = new byte[1 << 16];
                for (int n; (n = in.read(buf)) > 0; ) os.write(buf, 0, n);
            }
            Log.i(TAG, "home " + pkg + " copied for loading: " + out.length() + " bytes, "
                    + (android.os.SystemClock.elapsedRealtime() - start) + " ms");
            return out.getAbsolutePath();
        } catch (Exception e) {
            Log.w(TAG, "home " + pkg + " has no readable scene.zip: " + e);
            return null;
        }
    }
}
