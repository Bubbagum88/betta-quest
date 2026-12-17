package io.github.bubbagum88.questshell.settings;

import android.app.AlertDialog;
import android.content.Context;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Collections;
import java.util.Map;

import io.github.bubbagum88.questshell.core.Dialogs;

/**
 * A QuestEnhancer tweak as a Settings section: runs its check as root and
 * draws its switches, choices and buttons from the check's output, as QE's
 * manager does. Asks first where the catalog says to. Switches QE keeps in
 * its own preferences (for its hooks) are not shown: only QE reads those.
 */
final class TweakSection extends RootSection {
    private final Tweak tweak;

    TweakSection(Tweak tweak) {
        this.tweak = tweak;
    }

    @Override public String title() { return tweak.name; }
    @Override String tool() { return null; }
    @Override String missingToolText() { return ""; }
    @Override String statusCommand() { return tweak.wrappedCheck(); }

    @Override
    Map<String, String> parse(String output) {
        return Collections.singletonMap("output", output);
    }

    @Override
    void fill(Context context, LinearLayout box, Map<String, String> status) {
        String raw = status.get("output");
        int code = Tweak.exitCode(raw);
        String output = Tweak.checkOutput(raw);
        if (!tweak.summary.isEmpty()) box.addView(Ui.text(context, tweak.summary));
        if (code == 3) {
            box.addView(Ui.text(context, "\n" + (tweak.install.isEmpty()
                    ? "Not installed." : tweak.install)));
            return;
        }
        if (code != 0) {
            box.addView(Ui.text(context, "\nThe check failed (exit " + code + "):\n" + output));
            return;
        }
        boolean anyControl = false;
        for (Tweak.Control c : tweak.controls) {
            switch (c.type) {
                case "header":
                    box.addView(Ui.text(context, "\n" + c.label + (c.hint.isEmpty() ? "" : "\n" + c.hint)));
                    break;
                case "switch":
                    if (!c.preference.isEmpty()) break;
                    anyControl = true;
                    boolean on = c.isOn(output);
                    box.addView(Ui.toggle(context, c.label, on, checked -> confirmThen(context,
                            checked ? c.confirmOn : c.confirmOff,
                            () -> run(checked ? c.on : c.off),
                            () -> run(":"))));
                    if (!c.hint.isEmpty()) box.addView(Ui.text(context, c.hint));
                    break;
                case "choice":
                    anyControl = true;
                    RootOptions.Option[] options = new RootOptions.Option[c.options.size()];
                    for (int i = 0; i < options.length; i++) {
                        options[i] = new RootOptions.Option(c.options.get(i)[0], c.options.get(i)[1]);
                    }
                    box.addView(Ui.choice(context, c.label, options, c.chosen(output),
                            value -> confirmThen(context, c.confirm, () -> run(c.command(value)), null)));
                    break;
                case "button":
                    anyControl = true;
                    Button button = new Button(context);
                    Ui.styleButton(button, false);
                    button.setAllCaps(false);
                    button.setText(c.on.isEmpty() ? "Run" : c.on);
                    button.setOnClickListener(v -> confirmThen(context, c.confirm,
                            () -> run(c.run, 60, true), null));
                    box.addView(Ui.text(context, c.label));
                    box.addView(button);
                    break;
                default:
                    break;
            }
        }
        if (anyControl && "reboot".equals(tweak.after)) {
            box.addView(Ui.text(context, "\nChanges apply after a restart."));
        }
        if (!output.isEmpty() && !anyControl) box.addView(Ui.text(context, "\n" + output));
        TextView credit = Ui.text(context, "\nFrom QuestEnhancer. By " + tweak.author
                + (tweak.licence.isEmpty() ? "" : " (" + tweak.licence + ")") + ".");
        box.addView(credit);
    }

    /** Runs {@code go} after a Yes when {@code question} is set; else {@code cancelled}. */
    private static void confirmThen(Context context, String question, Runnable go, Runnable cancelled) {
        if (question == null || question.isEmpty()) {
            go.run();
            return;
        }
        Dialogs.show(context, new AlertDialog.Builder(context)
                .setMessage(question)
                .setPositiveButton("Yes", (d, w) -> go.run())
                .setNegativeButton("No", (d, w) -> { if (cancelled != null) cancelled.run(); })
                .setOnCancelListener(d -> { if (cancelled != null) cancelled.run(); })
        );
    }
}
