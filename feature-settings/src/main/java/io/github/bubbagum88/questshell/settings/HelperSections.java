package io.github.bubbagum88.questshell.settings;

import android.widget.Button;
import android.content.Context;
import android.widget.LinearLayout;

/** Fan, backlight and status LED on LineageOS, through Betta's root helper. */
final class HelperSections {
    private HelperSections() {}

    /** Display backlight: "get backlight" answers "N MAX". */
    static final class Backlight extends HelperSection {
        private static final RootOptions.Option[] LEVELS = {
                new RootOptions.Option("Low", "60"),
                new RootOptions.Option("Half", "127"),
                new RootOptions.Option("High", "200"),
                new RootOptions.Option("Max", "255"),
        };

        @Override public String title() { return "Backlight"; }
        @Override String readCommand() { return "get backlight"; }

        @Override
        void fill(Context context, LinearLayout box, String state) {
            String[] p = state.split(" ");
            box.addView(Ui.choice(context, "Value", LEVELS, RootOptions.indexOf(LEVELS, p[0]),
                    value -> send("backlight " + value)));
            box.addView(Ui.text(context, "\nNow " + p[0] + " of " + (p.length > 1 ? p[1] : "?") + "."));
        }
    }

    /** Status LED: "get led" answers "R G B". One colour; effects come later. */
    static final class Led extends HelperSection {
        private static final RootOptions.Option[] COLOURS = {
                new RootOptions.Option("Off", "0 0 0"),
                new RootOptions.Option("White", "255 255 255"),
                new RootOptions.Option("Blue", "0 160 255"),
                new RootOptions.Option("Red", "255 0 0"),
                new RootOptions.Option("Orange", "255 96 0"),
                new RootOptions.Option("Yellow", "255 208 0"),
                new RootOptions.Option("Green", "0 255 64"),
                new RootOptions.Option("Purple", "160 0 255"),
                new RootOptions.Option("Pink", "255 32 128"),
        };

        @Override public String title() { return "Status LED"; }
        @Override String readCommand() { return "get led"; }

        @Override
        void fill(Context context, LinearLayout box, String state) {
            box.addView(Ui.choice(context, "Colour", COLOURS, RootOptions.indexOf(COLOURS, state),
                    value -> send("led " + value)));
            box.addView(Ui.text(context, "\nA steady colour. Effects (rainbow, breathe) aren't on this build yet."));
        }
    }

    /** Fan: "get fan" answers the kernel's "RPM: N". Read only until the kernel has a user floor. */
    static final class Fan extends HelperSection {
        @Override public String title() { return "Fan"; }
        @Override String readCommand() { return "get fan"; }

        @Override
        void fill(Context context, LinearLayout box, String state) {
            box.addView(Ui.text(context, state));
            box.addView(Ui.text(context, "\nThe kernel runs the fan by temperature. A speed setting needs a kernel change."));
        }
    }

    /**
     * Root access from the adb shell, off by default. Turning it on asks
     * first. The image's root service has the final say (it only honours the
     * flag for a build signed with the pinned key).
     */
    static final class RootAccess extends HelperSection {
        @Override public String title() { return "Root access"; }
        @Override String readCommand() { return "get rootaccess"; }

        @Override
        void fill(Context context, LinearLayout box, String state) {
            boolean on = "on".equals(state);
            box.addView(Ui.text(context, on
                    ? "On: the adb shell can run as root."
                    : "Off: the adb shell runs as a normal user."));
            if (on) {
                Button off = new Button(context);
                Ui.styleButton(off, false);
                off.setText("Turn off");
                off.setOnClickListener(v -> send("rootaccess off"));
                box.addView(off);
                return;
            }
            // Settings opens in a panel, where dialogs can't be seen, so the
            // question is asked in place.
            Button ask = new Button(context);
            Ui.styleButton(ask, false);
            ask.setText("Turn on...");
            ask.setOnClickListener(v -> {
                box.removeAllViews();
                box.addView(Ui.text(context, "Allow root from adb?\n\nAnyone who can reach this headset's adb "
                        + "can then run commands as root. Turn it off again when you are done."));
                Button allow = new Button(context);
                Ui.styleButton(allow, false);
                allow.setText("Allow");
                allow.setOnClickListener(w -> send("rootaccess on"));
                box.addView(allow);
                Button cancel = new Button(context);
                Ui.styleButton(cancel, false);
                cancel.setText("Cancel");
                cancel.setOnClickListener(w -> send("get rootaccess"));
                box.addView(cancel);
            });
            box.addView(ask);
        }
    }
}
