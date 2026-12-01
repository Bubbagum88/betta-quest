package io.github.bubbagum88.betta.home;

import android.app.Activity;
import android.app.Presentation;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.DateFormat;
import java.util.Date;

/**
 * What the panel shows. For this first step it's a small screen of our own;
 * Betta's real screens (Library, Settings, Quick settings) move in next.
 */
final class PanelPresentation extends Presentation {
    private final Activity activity;
    private final Runnable onExit;
    private TextView clock;

    PanelPresentation(Activity activity, Display display, Runnable onExit) {
        super(activity, display);
        this.activity = activity;
        this.onExit = onExit;
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(getContext());
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.rgb(18, 22, 34));

        TextView title = text("Betta Home", 56);
        clock = text("", 32);
        TextView note = text("Experimental: an open-source home on OpenXR.\n"
                + "Meta's home is still there: press Exit or the Oculus button.", 22);

        Button library = button("Open Betta", () -> {
            // Started from the activity (display 0), not from this panel's
            // private display, so VrShell opens it as it opens any 2D app.
            Intent i = activity.getPackageManager()
                    .getLaunchIntentForPackage("io.github.bubbagum88.betta");
            if (i != null) activity.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            else note("Betta isn't installed.");
        });
        Button exit = button("Exit", onExit);

        root.addView(title);
        root.addView(clock);
        root.addView(note);
        root.addView(library);
        root.addView(exit);
        setContentView(root);
        tick();
    }

    private void note(String s) { clock.setText(s); }

    private void tick() {
        if (clock == null || !isShowing()) return;
        clock.setText(DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date()));
        clock.postDelayed(this::tick, 10_000);
    }

    private TextView text(String s, int sp) {
        TextView t = new TextView(getContext());
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, 12, 0, 12);
        return t;
    }

    private Button button(String s, Runnable action) {
        Button b = new Button(getContext());
        b.setText(s);
        b.setTextSize(26);
        b.setAllCaps(false);
        b.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(480, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = 16;
        b.setLayoutParams(lp);
        return b;
    }

    /** A pointer touch, in panel pixels. */
    void dispatchTouch(MotionEvent ev) {
        if (getWindow() != null) getWindow().getDecorView().dispatchTouchEvent(ev);
    }
}
