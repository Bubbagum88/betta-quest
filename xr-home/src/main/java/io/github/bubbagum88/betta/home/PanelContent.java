package io.github.bubbagum88.betta.home;

import android.app.Activity;
import android.content.Context;
import android.view.View;

/** What Betta Home's panel shows. Made on the main thread when the panel opens. */
public interface PanelContent {
    View view();

    default void onShow() {}

    default void onHide() {}

    default void destroy() {}

    interface Factory {
        /**
         * @param ui where the views live (the panel's display); its
         *     {@code startActivity} goes through {@code activity}, so apps
         *     open on the headset's main display
         * @param activity Betta Home's activity
         */
        PanelContent create(Context ui, Activity activity);
    }
}
