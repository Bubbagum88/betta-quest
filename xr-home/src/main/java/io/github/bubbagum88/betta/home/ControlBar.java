package io.github.bubbagum88.betta.home;

import android.app.Activity;
import android.app.Presentation;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.os.Bundle;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The strip under a window (spec 20), laid out the way the v50 system's
 * control bar is (its layout resource, read from the decompile): a 48 dp
 * strip with borderless buttons at the left in the order close, minimise,
 * back, the window's name centred across the strip, and the rest on the
 * right. Betta's own additions: the resize grip at the right end (the
 * system resizes from corner handles on the window instead, not built yet)
 * and, on Betta's own screen, the keyboard button in the minimise slot.
 *
 * Grabbing anywhere that is not a button moves the window (the system's bar
 * is a drag handle too). {@link HomeRenderer} decides move, resize or touch
 * from where the pointer went down, using {@link #BUTTONS_W} and {@link #GRIP_W}.
 * The glyphs and colours are Betta's own.
 */
final class ControlBar extends Presentation {
    /** Height in panel pixels: the system's bar is 48 dp, and Home draws at 160 dpi (1 dp = 1 px). */
    static final int H = 48;
    /** One button's zone: a 32 dp button with 8 dp either side. */
    static final int BUTTON_W = 48;
    /** The left button slots (close, minimise, back), always reserved so the zones never move. */
    static final int BUTTONS_W = 3 * BUTTON_W;
    /** Betta's resize grip at the right end. */
    static final int GRIP_W = 64;

    /**
     * The newer v50 dark set (quest1-DECOMP spec 58 section 2): control bar 0E161B, primary icon
     * F1F4F7, secondary white 60 % for the name, pressed overlay white 10 % behind a button.
     */
    private static final int BG = 0xFF0E161B, INK = 0xFFF1F4F7, MUTED = 0x99FFFFFF, HOVER = 0x19FFFFFF;

    private final String title;
    private final Runnable onClose, onMin, onBack;
    private final String minLabel;

    /**
     * @param onClose close; null for none (the slot stays empty)
     * @param minLabel the middle button's glyph ("–" minimise, the keyboard sign
     *     on Betta's own screen); null for none
     * @param onBack back, sent to the app in the window; null for none
     */
    ControlBar(Activity activity, Display display, String title, Runnable onClose,
               String minLabel, Runnable onMin, Runnable onBack) {
        super(activity, display);
        this.title = title;
        this.onClose = onClose;
        this.minLabel = minLabel;
        this.onMin = onMin;
        this.onBack = onBack;
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        FrameLayout root = new FrameLayout(getContext());
        root.setBackgroundColor(BG);

        // The name is centred across the whole strip, as on the system's bar.
        TextView name = new TextView(getContext());
        name.setText(title);
        name.setTextSize(16);
        name.setTextColor(MUTED);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams nameLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        nameLp.leftMargin = BUTTONS_W;
        nameLp.rightMargin = BUTTONS_W;   // kept symmetric so the name stays centred
        root.addView(name, nameLp);

        // Left: close, minimise, back.
        LinearLayout left = new LinearLayout(getContext());
        left.setOrientation(LinearLayout.HORIZONTAL);
        left.addView(button("✕", onClose));
        left.addView(button(minLabel, minLabel != null ? onMin : null));
        left.addView(button("←", onBack));
        root.addView(left, new FrameLayout.LayoutParams(BUTTONS_W, ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.LEFT));

        // Right end: Betta's resize grip.
        TextView grip = new TextView(getContext());
        grip.setText("⤢");
        grip.setTextSize(20);
        grip.setTextColor(MUTED);
        grip.setGravity(Gravity.CENTER);
        root.addView(grip, new FrameLayout.LayoutParams(GRIP_W, ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.RIGHT));
        setContentView(root);
    }

    /** A borderless button in one slot; with no action the slot is left empty. */
    private TextView button(String glyph, Runnable action) {
        TextView t = new TextView(getContext());
        t.setLayoutParams(new LinearLayout.LayoutParams(BUTTON_W, ViewGroup.LayoutParams.MATCH_PARENT));
        if (glyph == null || action == null) return t;
        t.setText(glyph);
        t.setTextSize(18);
        t.setTextColor(INK);
        t.setGravity(Gravity.CENTER);
        // A round highlight behind the glyph while pressed (the system's buttons are
        // borderless until touched).
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(HOVER);
        int inset = (BUTTON_W - 32) / 2, insetV = (H - 32) / 2;
        android.graphics.drawable.StateListDrawable bg = new android.graphics.drawable.StateListDrawable();
        bg.addState(new int[] {android.R.attr.state_pressed},
                new InsetDrawable(d, inset, insetV, inset, insetV));
        t.setBackground(bg);
        t.setClickable(true);
        t.setOnClickListener(v -> action.run());
        return t;
    }

    /** A pointer touch, in panel pixels. */
    void dispatchTouch(MotionEvent ev) {
        if (getWindow() != null) getWindow().getDecorView().dispatchTouchEvent(ev);
    }
}
