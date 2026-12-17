package io.github.bubbagum88.questshell.settings;

import android.content.Context;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.bubbagum88.questshell.core.MetaPreferences;

import java.util.Map;

/**
 * Controllers › Button remapping (spec 21): any button can do another's
 * job, an accessibility feature. Read from and saved to Meta's preference
 * store (the same keys stock uses, so it applies in every app and shows the
 * mapping stock saved). Changes stay on screen until Save; Reset maps every
 * button back to itself. A mapping with no trigger left is refused.
 */
final class ButtonMappingSection extends RootSection {
    @Override public String title() { return "Button remapping"; }

    @Override String tool() { return MetaPreferences.TOOL; }

    @Override String missingToolText() {
        return "This firmware has no " + MetaPreferences.TOOL + ", so the mapping can't be read or saved.";
    }

    @Override String statusCommand() {
        return MetaPreferences.getCommand(ButtonMapping.KEY, ButtonMapping.MODE_KEY);
    }

    @Override Map<String, String> parse(String output) { return MetaPreferences.parse(output); }

    @Override
    void fill(Context context, LinearLayout box, Map<String, String> status) {
        ButtonMapping mapping = ButtonMapping.parse(status.get(ButtonMapping.KEY));
        box.addView(Ui.text(context, mapping.isDefault()
                ? "Every button does its own job."
                : "Saved mapping: " + mapping.toJson()));
        LinearLayout rows = new LinearLayout(context);
        rows.setOrientation(LinearLayout.VERTICAL);
        TextView problem = Ui.text(context, "");
        Runnable redraw = new Runnable() {
            @Override public void run() {
                rows.removeAllViews();
                side(context, rows, "Left controller", ButtonMapping.LEFT, mapping, this);
                side(context, rows, "Right controller", ButtonMapping.RIGHT, mapping, this);
                String why = mapping.problem();
                problem.setText(why == null ? "" : why);
            }
        };
        redraw.run();
        box.addView(rows);
        box.addView(problem);
        LinearLayout buttons = new LinearLayout(context);
        buttons.addView(button(context, "Save", () -> {
            if (mapping.problem() != null) return;
            run(MetaPreferences.setJsonCommand(ButtonMapping.KEY, mapping.toJson()));
        }));
        buttons.addView(button(context, "Reset", () -> run(
                MetaPreferences.setJsonCommand(ButtonMapping.KEY, "{}") + " && "
                + MetaPreferences.setCommand(ButtonMapping.MODE_KEY, "0"))));
        box.addView(buttons);
    }

    private static void side(Context context, LinearLayout rows, String heading, int[] buttons,
                             ButtonMapping mapping, Runnable redraw) {
        rows.addView(Ui.text(context, heading));
        for (int button : buttons) {
            int[] jobs = ButtonMapping.choices(button);
            RootOptions.Option[] options = new RootOptions.Option[jobs.length];
            int selected = -1;
            for (int i = 0; i < jobs.length; i++) {
                options[i] = new RootOptions.Option(ButtonMapping.NAMES[jobs[i]], String.valueOf(jobs[i]));
                if (jobs[i] == mapping.target(button)) selected = i;
            }
            rows.addView(Ui.choice(context, ButtonMapping.NAMES[button] + " does", options, selected, value -> {
                mapping.set(button, Integer.parseInt(value));
                redraw.run();
            }));
        }
    }

    private static Button button(Context context, String label, Runnable click) {
        Button b = new Button(context);
        Ui.styleButton(b, false);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener(v -> click.run());
        return b;
    }
}
