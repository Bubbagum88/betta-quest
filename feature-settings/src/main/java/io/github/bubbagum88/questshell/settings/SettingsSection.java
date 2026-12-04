package io.github.bubbagum88.questshell.settings;

import android.content.Context;
import android.view.View;

import io.github.bubbagum88.questshell.core.ShellHost;

/** One section of the Settings feature. Each is self-contained (spec 05). */
interface SettingsSection {
    String title();

    /** Builds the section's view fresh each time it opens. */
    View createView(Context context);

    /**
     * The same, for a section that changes what the rest of the shell shows
     * (hidden apps, pins): it calls {@link ShellHost#refresh()} after a change.
     */
    default View createView(Context context, ShellHost host) {
        return createView(context);
    }
}
