package io.github.bubbagum88.betta.home;

import android.app.Activity;
import android.app.Presentation;
import android.os.Bundle;
import android.util.Log;
import android.view.Display;
import android.view.MotionEvent;

/**
 * A Betta panel that is only its content: the dock, or a Betta screen such as
 * Settings opened on its own panel. Unlike {@link PanelPresentation} it adds no
 * top bar (the main panel has one; stock Betta's panels do not). Lives on its
 * own private VirtualDisplay, like every Home panel.
 */
final class SimplePresentation extends Presentation {
    private final Activity activity;
    private final PanelContent.Factory factory;
    private final PanelPresentation.AppWindows windows;
    private PanelContent content;

    SimplePresentation(Activity activity, Display display, PanelContent.Factory factory,
                       PanelPresentation.AppWindows windows) {
        super(activity, display);
        this.activity = activity;
        this.factory = factory;
        this.windows = windows;
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        try {
            content = factory.create(new LaunchContext(getContext(), activity, windows), activity);
            setContentView(content.view());
        } catch (RuntimeException e) {
            Log.e(HomeRenderer.TAG, "panel content failed", e);
        }
    }

    @Override protected void onStart() {
        super.onStart();
        if (content != null) content.onShow();
    }

    @Override protected void onStop() {
        if (content != null) content.onHide();
        super.onStop();
    }

    void destroyContent() {
        if (content != null) content.destroy();
        content = null;
    }

    /** A pointer touch, in panel pixels. */
    void dispatchTouch(MotionEvent ev) {
        if (getWindow() != null) getWindow().getDecorView().dispatchTouchEvent(ev);
    }

    /** A mouse-wheel scroll, in panel pixels. */
    void dispatchScroll(MotionEvent ev) {
        if (getWindow() != null) getWindow().getDecorView().dispatchGenericMotionEvent(ev);
    }
}
