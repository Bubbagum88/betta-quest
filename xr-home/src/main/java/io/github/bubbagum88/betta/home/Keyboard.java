package io.github.bubbagum88.betta.home;

import android.app.Presentation;
import android.content.Context;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;

/**
 * Betta Home's keyboard (specs 30 and 38): a panel of keys Home draws like
 * any other panel. It only turns presses into output for a {@link Sink}, so
 * whatever receives the text (a field on Betta's screen, an app window) can
 * be swapped without touching the keys. English (US) layout and a symbols
 * page for now; other languages later.
 */
final class Keyboard extends Presentation {
    static final int W = 1024, H = 320;

    /** Where typed text goes. Spec 30's three kinds: text, compose, command. */
    interface Sink {
        void text(String text);
        /** BACKSPACE, ACTION_KEY or DISMISS. */
        void command(String name);
    }

    private static final String[][] LETTERS = {
            {"q", "w", "e", "r", "t", "y", "u", "i", "o", "p"},
            {"a", "s", "d", "f", "g", "h", "j", "k", "l"},
            {"z", "x", "c", "v", "b", "n", "m", ",", "."},
    };
    private static final String[][] SYMBOLS = {
            {"1", "2", "3", "4", "5", "6", "7", "8", "9", "0"},
            {"@", "#", "$", "%", "&", "-", "+", "(", ")"},
            {"*", "\"", "'", ":", ";", "!", "?", "/", "_"},
    };

    private volatile Sink sink;
    private boolean shift, symbols;
    private LinearLayout keys;

    Keyboard(Context context, Display display) {
        super(context, display);
    }

    /** Main thread. Null: typing goes nowhere (the keyboard is about to close). */
    void setSink(Sink sink) { this.sink = sink; }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        keys = new LinearLayout(getContext());
        keys.setOrientation(LinearLayout.VERTICAL);
        keys.setBackgroundColor(Color.rgb(28, 32, 44));
        keys.setPadding(8, 8, 8, 8);
        setContentView(keys);
        build();
    }

    private void build() {
        keys.removeAllViews();
        String[][] page = symbols ? SYMBOLS : LETTERS;
        for (int r = 0; r < page.length; r++) {
            LinearLayout row = row();
            if (r == 2 && !symbols) row.addView(key(shift ? "SHIFT" : "shift", 1.5f, () -> { shift = !shift; build(); }));
            for (String k : page[r]) {
                String out = shift ? k.toUpperCase() : k;
                row.addView(key(out, 1f, () -> {
                    send(out);
                    if (shift) { shift = false; build(); }
                }));
            }
            if (r == 2) row.addView(key("⌫", 1.5f, () -> command("BACKSPACE")));
            keys.addView(row, rowParams());
        }
        LinearLayout last = row();
        last.addView(key(symbols ? "abc" : "?123", 1.5f, () -> { symbols = !symbols; build(); }));
        last.addView(key("space", 5f, () -> send(" ")));
        last.addView(key("Enter", 1.5f, () -> command("ACTION_KEY")));
        last.addView(key("Hide", 1.5f, () -> command("DISMISS")));
        keys.addView(last, rowParams());
    }

    private void send(String text) {
        Sink s = sink;
        if (s != null) s.text(text);
    }

    private void command(String name) {
        Sink s = sink;
        if (s != null) s.command(name);
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        return row;
    }

    private static LinearLayout.LayoutParams rowParams() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
    }

    private Button key(String label, float weight, Runnable action) {
        Button b = new Button(getContext());
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(22);
        b.setOnClickListener(v -> action.run());
        b.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight));
        return b;
    }

    /** A pointer touch, in keyboard pixels. */
    void dispatchTouch(MotionEvent ev) {
        if (getWindow() != null) getWindow().getDecorView().dispatchTouchEvent(ev);
    }
}
