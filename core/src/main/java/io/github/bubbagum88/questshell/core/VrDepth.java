package io.github.bubbagum88.questshell.core;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import java.util.Map;
import java.util.WeakHashMap;

/** Stereoscopic 3D pop-out depth for a View. */
public final class VrDepth {
    private static final String PREFS = "ui";
    private static final String KEY_STEREO = "stereo_3d";

    public static final class Depth {
        final float normalPx, hoverPx, pressedPx;
        public Depth(float normalPx, float hoverPx, float pressedPx) {
            this.normalPx = normalPx;
            this.hoverPx = hoverPx;
            this.pressedPx = pressedPx;
        }
    }

    public static final Depth DEFAULT_DEPTH = new Depth(1.5f, 3f, 0.5f);

    private static final Map<View, Depth> DEPTHS = new WeakHashMap<>();

    private VrDepth() {}

    public static boolean isStereoEnabled(Context context) {
        return Storage.prefs(context, PREFS).getBoolean(KEY_STEREO, false);
    }

    public static void setStereoEnabled(Context context, boolean enabled) {
        Storage.prefs(context, PREFS).edit().putBoolean(KEY_STEREO, enabled).apply();
    }

    public static void set(View view, Depth depth) {
        if (view == null) return;
        DEPTHS.put(view, depth);

        if (view.isAttachedToWindow()) {
            unclipHierarchy(view);
        } else {
            view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(View v) { unclipHierarchy(v); }
                @Override public void onViewDetachedFromWindow(View v) {}
            });
        }
    }

    private static void unclipHierarchy(View view) {
        ViewParent p = view.getParent();
        while (p instanceof ViewGroup && !(p instanceof StereoLayout)) {
            ViewGroup vg = (ViewGroup) p;
            vg.setClipChildren(false);
            vg.setClipToPadding(false);
            p = vg.getParent();
        }
    }

    static void applyEye(int eye) {
        if (eye == 0) {
            for (View v : DEPTHS.keySet()) {
                if (v != null) v.setTranslationX(0f);
            }
            return;
        }

        for (Map.Entry<View, Depth> entry : DEPTHS.entrySet()) {
            View v = entry.getKey();
            if (v == null || !v.isAttachedToWindow() || !v.isEnabled()) continue;
            Depth d = entry.getValue();

            float px;
            if (v.isPressed()) px = d.pressedPx;
            else if (v.isHovered() || v.isFocused()) px = d.hoverPx;
            else px = d.normalPx;

            // Crossed disparity: Left eye (eye = -1) shifts right (+), Right eye (eye = +1) shifts left (-)
            v.setTranslationX(-eye * px);
        }
    }
}
