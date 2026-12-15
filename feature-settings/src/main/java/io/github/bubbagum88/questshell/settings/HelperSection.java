package io.github.bubbagum88.questshell.settings;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.LinearLayout;

import io.github.bubbagum88.questshell.core.Helper;

/**
 * A settings section on LineageOS that reads and sets hardware through
 * Betta's root helper (core {@link Helper}), by named commands. Opening it
 * reads the state with {@link #readCommand()}; every change sends one
 * command and reads the state again. All off the main thread.
 */
abstract class HelperSection implements SettingsSection {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    /** The "get ..." command that reads the state. */
    abstract String readCommand();

    /** Adds the controls for this state (the text after "ok ") to {@code box}. */
    abstract void fill(Context context, LinearLayout box, String state);

    private LinearLayout box;
    private Context context;

    @Override
    public final View createView(Context context) {
        this.context = context;
        box = Ui.column(context);
        refresh(null);
        return box;
    }

    /** Sends one command, then re-reads the state. A refusal is shown. */
    final void send(String command) {
        if (command == null) return;
        box.removeAllViews();
        box.addView(Ui.text(context, "Working..."));
        new Thread(() -> {
            String answer = Helper.request(context, command);
            String note = answer != null && answer.startsWith("ok") ? null : failure(answer);
            MAIN.post(() -> refresh(note));
        }, "betta-helper").start();
    }

    private void refresh(String note) {
        box.removeAllViews();
        box.addView(Ui.text(context, "Reading..."));
        new Thread(() -> {
            String answer = Helper.request(context, readCommand());
            MAIN.post(() -> {
                box.removeAllViews();
                if (note != null) box.addView(Ui.text(context, note));
                if (answer != null && answer.startsWith("ok")) fill(context, box, answer.substring(2).trim());
                else box.addView(Ui.text(context, failure(answer)));
            });
        }, "betta-helper").start();
    }

    private static String failure(String answer) {
        return answer == null
                ? "Betta's root helper didn't answer. It needs the system's root service (LineageOS image)."
                : "The helper said: " + answer;
    }
}
