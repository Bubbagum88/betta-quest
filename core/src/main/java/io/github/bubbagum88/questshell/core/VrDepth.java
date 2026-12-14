package io.github.bubbagum88.questshell.core;

import android.content.Context;
import android.view.View;

/**
 * Per-view depth for stereoscopic panels.
 *
 * RECONSTRUCTED STUB (2026-12-14): commit 104c2ef ("Stereoscopic 3D
 * support") uses this class but never committed it. This stub only has the
 * members that commit calls, so main builds again. Stereo stays OFF
 * ({@link #isStereoEnabled} returns false), so panels draw mono exactly as
 * before 104c2ef, and {@link #set} records nothing. Replace with
 * Anonymous941's original when it is pushed.
 */
public final class VrDepth {
    /** Depth given to ordinary controls (buttons, dock tiles). */
    public static final float DEFAULT_DEPTH = 0f;

    private VrDepth() {}

    /** Stub: the original's depth handling is unknown; does nothing. */
    public static void set(View view, float depth) {}

    /** Stub: stereo is off until the original class is restored. */
    public static boolean isStereoEnabled(Context context) {
        return false;
    }
}
