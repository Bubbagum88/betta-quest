package io.github.bubbagum88.questshell.settings;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;

import io.github.bubbagum88.questshell.core.VrDepth;

/** Display › 3D: the switch for Betta's stereoscopic pop-out ({@link VrDepth}). */
final class StereoSection implements SettingsSection {
    @Override public String title() { return "3D"; }

    @Override
    public View createView(Context context) {
        LinearLayout box = Ui.column(context);
        box.addView(Ui.toggle(context, "Stereoscopic 3D", VrDepth.isStereoEnabled(context),
                on -> VrDepth.setStereoEnabled(context, on)));
        box.addView(Ui.text(context, "\nDraws Betta's panels in 3D, with parts that pop out. "
                + "Applies to panels opened after the change."));
        return box;
    }
}
