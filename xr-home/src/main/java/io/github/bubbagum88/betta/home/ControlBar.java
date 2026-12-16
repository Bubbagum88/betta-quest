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
 * The strip under a window, in stock Betta's colours: the window's name (grab
 * it to move the window), a round button (minimise, or the keyboard on Betta's
 * own screen), the red close, and the resize grip at the right end.
 * Moving and resizing are decided by {@link HomeRenderer} from where on the bar
 * the pointer went down, using the {@code MIN_W} / {@code CLOSE_W} / {@code GRIP_W} zones.
 */
final class ControlBar extends Presentation {
    static final int H = 56;
    /** Width in panel pixels of the grip (left), minimise and close (right) zones. */
    static final int CLOSE_W = 96, GRIP_W = 96, MIN_W = 96;

    /** Stock Betta's colours (core colors.xml, the Betta Classic theme): light strip, dark text. */
    private static final int BG = 0xFFE2E8F0, INK = 0xFF0F172A, MUTED = 0xFF64748B,
            CLOSE = 0xFFDC2626, BUTTON = 0xFFCBD5E1;

    private final String title;
    private final Runnable onClose;
    private final String minLabel;
    private final Runnable onMinimize;

    /**
     * @param onClose the red button at the right end; null for none
     * @param minLabel the round button left of it ("–" for minimise, the
     *     keyboard sign on Betta's own screen); null for none
     */
    ControlBar(Activity activity, Display display, String title, Runnable onClose,
               String minLabel, Runnable onMinimize) {
        super(activity, display);
        this.title = title;
        this.onClose = onClose;
        this.minLabel = minLabel;
        this.onMinimize = onMinimize;
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundColor(BG);

        // Left to right: the name (grab it to move), then the round minimise and red
        // close buttons near the right end as on stock Betta's window strip, and the
        // resize grip last (HomeRenderer.startDrag reads these zones by x).
        TextView grip = zone("\u2922", GRIP_W, 0, MUTED);
        TextView name = zone(title, 0, 0, MUTED);
        name.setTextSize(18);
        row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        if (minLabel != null) {
            TextView min = zone(minLabel, MIN_W, BUTTON, INK);
            min.setOnClickListener(v -> onMinimize.run());
            row.addView(min);
        } else {
            row.addView(zone("", MIN_W, 0, INK));
        }
        if (onClose != null) {
            TextView close = zone("\u2715", CLOSE_W, CLOSE, Color.WHITE);
            close.setOnClickListener(v -> onClose.run());
            row.addView(close);
        } else {
            row.addView(zone("", CLOSE_W, 0, INK));
        }
        row.addView(grip);
        setContentView(row);
    }

    /** A zone of the strip; {@code circle} != 0 draws a round button of that colour behind the text. */
    private TextView zone(String text, int widthPx, int circle, int ink) {
        TextView t = new TextView(getContext());
        t.setText(text);
        t.setTextSize(circle != 0 ? 18 : 24);
        t.setTextColor(ink);
        t.setGravity(Gravity.CENTER);
        if (circle != 0) {
            android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
            d.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            d.setColor(circle);
            // A 40 px circle centred in the zone.
            int inset = (Math.min(widthPx, H) - 40) / 2;
            t.setBackground(new android.graphics.drawable.InsetDrawable(d,
                    (widthPx - 40) / 2, inset, (widthPx - 40) / 2, inset));
        }
        if (widthPx > 0) t.setLayoutParams(new LinearLayout.LayoutParams(widthPx, ViewGroup.LayoutParams.MATCH_PARENT));
        return t;
    }

    /** A pointer touch, in panel pixels. */
    void dispatchTouch(MotionEvent ev) {
        if (getWindow() != null) getWindow().getDecorView().dispatchTouchEvent(ev);
    }
}
