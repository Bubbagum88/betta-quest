package io.github.bubbagum88.betta.home;

import android.app.Activity;
import android.app.Presentation;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Log;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.DateFormat;
import java.util.Date;

/**
 * The panel: a top bar (name, clock, Exit) over the content the app gives
 * (Betta's screen). Lives on Home's private VirtualDisplay.
 */
final class PanelPresentation extends Presentation {
    private final Activity activity;
    private final PanelContent.Factory factory;
    private final Runnable onExit;
    private final AppWindows windows;
    private PanelContent content;
    private TextView clock;

    /** Opens an app in a window inside Home; false: open it the usual way. */
    interface AppWindows { boolean open(android.content.Intent intent); }

    PanelPresentation(Activity activity, Display display, PanelContent.Factory factory,
                      Runnable onExit, AppWindows windows) {
        super(activity, display);
        this.activity = activity;
        this.factory = factory;
        this.onExit = onExit;
        this.windows = windows;
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(getContext());
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(18, 22, 34));

        LinearLayout bar = new LinearLayout(getContext());
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(24, 8, 24, 8);
        TextView title = text("Betta Home", 24);
        clock = text("", 24);
        clock.setGravity(Gravity.CENTER);
        Button exit = new Button(getContext());
        exit.setText("Exit");
        exit.setAllCaps(false);
        exit.setOnClickListener(v -> onExit.run());
        bar.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(clock, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(exit);
        root.addView(bar);

        View body;
        try {
            content = factory.create(new LaunchContext(getContext(), activity, windows), activity);
            body = content.view();
        } catch (RuntimeException e) {
            Log.e(HomeRenderer.TAG, "panel content failed", e);
            body = text("Betta's screen failed to open: " + e, 20);
        }
        root.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        tick();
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

    private void tick() {
        if (clock == null) return;
        clock.setText(DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date()));
        clock.postDelayed(this::tick, 10_000);
    }

    private TextView text(String s, int sp) {
        TextView t = new TextView(getContext());
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(Color.WHITE);
        return t;
    }

    /** A pointer touch, in panel pixels. */
    void dispatchTouch(MotionEvent ev) {
        if (getWindow() != null) getWindow().getDecorView().dispatchTouchEvent(ev);
    }
}
