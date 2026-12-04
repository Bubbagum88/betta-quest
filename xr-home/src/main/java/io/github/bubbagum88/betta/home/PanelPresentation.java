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
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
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
    private final Keyboards keyboards;
    private PanelContent content;
    private TextView clock;

    /** Opens an app in a window inside Home; false: open it the usual way. */
    interface AppWindows { boolean open(android.content.Intent intent); }

    /** Home's keyboard panel. */
    interface Keyboards {
        void open(Keyboard.Sink sink);
        void close();
        /** Type into the app window last pointed into. */
        void openForApp();
    }

    PanelPresentation(Activity activity, Display display, PanelContent.Factory factory,
                      Runnable onExit, AppWindows windows, Keyboards keyboards) {
        super(activity, display);
        this.activity = activity;
        this.factory = factory;
        this.onExit = onExit;
        this.windows = windows;
        this.keyboards = keyboards;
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
        Button keys = new Button(getContext());
        keys.setText("Keyboard");
        keys.setAllCaps(false);
        keys.setOnClickListener(v -> keyboards.openForApp());
        bar.addView(keys);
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
        // A text field on Betta's screen opens Home's keyboard; leaving it closes it.
        root.getViewTreeObserver().addOnGlobalFocusChangeListener((old, now) -> {
            if (now instanceof TextView && now.onCheckIsTextEditor()) {
                // Android's own keyboard would open on the headset's main display.
                ((TextView) now).setShowSoftInputOnFocus(false);
                keyboards.open(fieldSink((TextView) now));
            } else if (old instanceof TextView && old.onCheckIsTextEditor()) {
                keyboards.close();
            }
        });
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

    /** Typing into a field on Betta's screen, the way an input method would (spec 30). */
    private Keyboard.Sink fieldSink(TextView field) {
        EditorInfo info = new EditorInfo();
        InputConnection ic = field.onCreateInputConnection(info);
        return new Keyboard.Sink() {
            @Override public void text(String text) {
                if (ic != null) ic.commitText(text, 1);
            }

            @Override public void command(String name) {
                if (ic == null) return;
                switch (name) {
                    case "BACKSPACE": {
                        CharSequence selected = ic.getSelectedText(0);
                        if (selected != null && selected.length() > 0) ic.commitText("", 1);
                        else ic.deleteSurroundingText(1, 0);
                        break;
                    }
                    case "ACTION_KEY": {
                        int action = info.imeOptions & EditorInfo.IME_MASK_ACTION;
                        boolean multiLine = (info.inputType & android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0;
                        if (multiLine || (info.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0) {
                            ic.commitText("\n", 1);
                            break;
                        }
                        if (action == EditorInfo.IME_ACTION_UNSPECIFIED || action == EditorInfo.IME_ACTION_NONE)
                            action = EditorInfo.IME_ACTION_DONE;
                        ic.performEditorAction(action);
                        // Go, search, send and done hide the keyboard; next keeps it.
                        if (action != EditorInfo.IME_ACTION_NEXT && action != EditorInfo.IME_ACTION_PREVIOUS) {
                            field.clearFocus();
                            keyboards.close();
                        }
                        break;
                    }
                    case "DISMISS":
                        field.clearFocus();
                        keyboards.close();
                        break;
                }
            }
        };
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
