package io.github.bubbagum88.betta.home;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.os.Bundle;

/**
 * The panel's context, with app launches sent through Home's activity. A
 * start from the panel's own (private) display would try to open the app
 * there, where only Betta's windows may appear.
 */
final class LaunchContext extends ContextWrapper {
    private final Activity activity;

    LaunchContext(Context panel, Activity activity) {
        super(panel);
        this.activity = activity;
    }

    @Override public void startActivity(Intent intent) {
        activity.startActivity(intent);
    }

    @Override public void startActivity(Intent intent, Bundle options) {
        activity.startActivity(intent, options);
    }
}
