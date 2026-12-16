package io.github.bubbagum88.betta.home;

import android.app.Activity;
import android.app.Presentation;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The bar under a window: close on the left, the window's name in the middle
 * (grab it to move the window), minimise and a grip on the right (grab the
 * grip to resize).
 * Moving and resizing are decided by {@link HomeRenderer} from where on the bar
 * the pointer went down, using the {@code CLOSE_W} / {@code GRIP_W} zones.
 */
final class ControlBar extends Presentation {
    static final int H = 56;
    /** Width in panel pixels of the close and grip zones. */
    static final int CLOSE_W = 96, GRIP_W = 96, MIN_W = 96;

    private final String title;
    private final boolean closable;
    private final Runnable onClose;
    private final Runnable onMinimize;

    ControlBar(Activity activity, Display display, String title, boolean closable, Runnable onClose,
                Runnable onMinimize) {
        super(activity, display);
        this.title = title;
        this.closable = closable;
        this.onClose = onClose;
        this.onMinimize = onMinimize;
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundColor(Color.rgb(30, 36, 54));

        TextView close = zone(closable ? "✕" : "", CLOSE_W);
        if (closable) close.setOnClickListener(v -> onClose.run());
        TextView name = zone(title, 0);
        name.setTextSize(18);
        TextView grip = zone("⤢", GRIP_W);
        row.addView(close);
        row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        if (closable) {   // an app window; Betta's own screen has nothing to minimise to
            TextView min = zone("–", MIN_W);
            min.setOnClickListener(v -> onMinimize.run());
            row.addView(min);
        }
        row.addView(grip);
        setContentView(row);
    }

    private TextView zone(String text, int widthPx) {
        TextView t = new TextView(getContext());
        t.setText(text);
        t.setTextSize(24);
        t.setTextColor(Color.WHITE);
        t.setGravity(Gravity.CENTER);
        if (widthPx > 0) t.setLayoutParams(new LinearLayout.LayoutParams(widthPx, ViewGroup.LayoutParams.MATCH_PARENT));
        return t;
    }

    /** A pointer touch, in panel pixels. */
    void dispatchTouch(MotionEvent ev) {
        if (getWindow() != null) getWindow().getDecorView().dispatchTouchEvent(ev);
    }
}
