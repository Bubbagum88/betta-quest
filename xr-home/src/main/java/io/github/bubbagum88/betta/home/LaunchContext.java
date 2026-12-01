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
        if (isAppLaunch(intent) && windows.open(intent)) return;
        activity.startActivity(intent);
    }

    @Override public void startActivity(Intent intent, Bundle options) {
        activity.startActivity(intent, options);
    }

    private static boolean isAppLaunch(Intent intent) {
        return Intent.ACTION_MAIN.equals(intent.getAction()) && intent.getComponent() != null
                && intent.hasCategory(Intent.CATEGORY_LAUNCHER);
    }
}
