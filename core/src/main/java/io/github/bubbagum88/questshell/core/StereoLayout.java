package io.github.bubbagum88.questshell.core;

import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;

/**
 * Lays a panel's content out for a stereo (top/bottom) layer.
 *
 * RECONSTRUCTED STUB (2026-12-14): commit 104c2ef ("Stereoscopic 3D
 * support") uses this class but never committed it. This stub only wraps
 * the content once, so it draws mono. It is never created while
 * {@link VrDepth#isStereoEnabled} is false. Replace with Anonymous941's
 * original when it is pushed.
 */
public class StereoLayout extends FrameLayout {
    public StereoLayout(Context context, View content) {
        super(context);
        addView(content);
    }
}
