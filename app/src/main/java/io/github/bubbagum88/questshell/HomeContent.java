package io.github.bubbagum88.questshell;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import io.github.bubbagum88.betta.home.PanelContent;

/**
 * What Betta Home's panel shows: Betta's screen, or the controller test,
 * with a button row at the top to switch. The test can also be started from
 * outside (an intent extra on HomeActivity) while Home is running, without
 * rebuilding the activity.
 */
final class HomeContent implements PanelContent {
    private static final String TAG = "ControllerTest";

    private final PanelContent screen;
    private final ControllerTestContent test;
    private final LinearLayout root;
    private final FrameLayout body;
    private final Button toggle;
    private boolean showingTest;
    private boolean shown;

    HomeContent(Context ui, Activity activity, PanelContent screen) {
        this.screen = screen;
        this.test = new ControllerTestContent(ui, activity);
        root = new LinearLayout(ui);
        root.setOrientation(LinearLayout.VERTICAL);
        toggle = new Button(ui);
        toggle.setAllCaps(false);
        toggle.setTextColor(Color.WHITE);
        toggle.setOnClickListener(v -> showTest(!showingTest));
        root.addView(toggle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        body = new FrameLayout(ui);
        root.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        body.addView(screen.view());
        toggle.setText("Controller test");
        // Stock Betta has no button row over the Library: the switch shows only while the
        // test is up (to get back). The test opens with the intent extra (docs/HEADSET-CHECK.md).
        toggle.setVisibility(View.GONE);
        Log.i(TAG, "home content created");
    }

    /** Main thread. */
    void showTest(boolean on) {
        if (on == showingTest) return;
        Log.i(TAG, on ? "showing the controller test" : "back to Betta's screen");
        if (shown) (on ? screen : test).onHide();
        showingTest = on;
        body.removeAllViews();
        body.addView(on ? test.view() : screen.view());
        toggle.setText(on ? "Back to Betta" : "Controller test");
        toggle.setVisibility(on ? View.VISIBLE : View.GONE);
        if (shown) (on ? test : screen).onShow();
    }

    @Override public View view() { return root; }

    @Override public void onShow() {
        shown = true;
        Log.i(TAG, "home content shown (" + (showingTest ? "test" : "screen") + ")");
        (showingTest ? test : screen).onShow();
    }

    @Override public void onHide() {
        shown = false;
        (showingTest ? test : screen).onHide();
    }

    @Override public void destroy() {
        test.destroy();
        screen.destroy();
    }
}
