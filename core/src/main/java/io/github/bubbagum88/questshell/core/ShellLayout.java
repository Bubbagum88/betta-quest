package io.github.bubbagum88.questshell.core;

import android.content.Context;
import android.view.View;

import java.util.List;

/**
 * Arranges the features' views into one screen. A layout only places the
 * system surfaces ({@link Slot}); how they look is the {@link Theme}.
 * The two are chosen separately.
 */
public interface ShellLayout {
    String id();

    String name();

    /**
     * Builds the screen. For each feature call
     * {@code feature.createView(host, parent)} exactly once.
     */
    View build(Context ui, Theme theme, List<ShellFeature> features, ShellHost host);
}
