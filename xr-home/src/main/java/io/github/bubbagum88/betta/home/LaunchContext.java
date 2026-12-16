package io.github.bubbagum88.betta.home;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.os.Bundle;

/**
 * The panel's context, with app launches sent to Home. A plain app launch
 * (an explicit component, no options) opens in a window inside Home when
 * Home can host it; anything else, or when it can't, goes through Home's
 * activity so it opens on the main display as VrShell's window. A start
 * from the panel's own (private) display would try to open the app there,
 * where only Betta's windows may appear.
 */
final class LaunchContext extends ContextWrapper {
    private final Activity activity;
    private final PanelPresentation.AppWindows windows;

    LaunchContext(Context panel, Activity activity, PanelPresentation.AppWindows windows) {
        super(panel);
        this.activity = activity;
        this.windows = windows;
    }

    @Override public void startActivity(Intent intent) {
        Intent window = asWindow(intent);
        if (window != null && windows.open(window)) return;
        escape(intent, window == null ? "nothing answers it" : "no window available");
        activity.startActivity(intent);
    }

    @Override public void startActivity(Intent intent, Bundle options) {
        // Options (animations, display) say nothing a window needs; treat it as the plain start.
        Intent window = asWindow(intent);
        if (window != null && windows.open(window)) return;
        escape(intent, window == null ? "nothing answers it (with options)" : "no window available");
        activity.startActivity(intent, options);
    }

    /**
     * Every launch that leaves Home for the flat Android screen goes through
     * here, so one log line names it: {@code adb logcat -d -s BettaHome | findstr escape}.
     */
    private static void escape(Intent intent, String why) {
        android.util.Log.w(HomeRenderer.TAG, "escape to the flat screen: " + why + ": " + intent);
    }

    /**
     * The intent to open in a window inside Home, or null to start it the
     * usual way (which leaves Home for a flat screen). Every start that names
     * or resolves to an activity goes to a window: launcher tiles, settings
     * pages, shares, uninstalls, open-file. Home's renderer resolves implicit
     * intents and refuses VR apps (they take the view).
     */
    private Intent asWindow(Intent intent) {
        if (intent.getComponent() != null) return intent;
        return getPackageManager().resolveActivity(intent, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY) != null
                ? intent : null;
    }
}
