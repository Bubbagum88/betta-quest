package io.github.bubbagum88.questshell.core;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/** Today's arrangement: every feature stacked top to bottom with a heading. The default, so nothing changes. */
final class StackedLayout implements ShellLayout {
    static final String ID = "stacked";

    @Override public String id() { return ID; }

    @Override public String name() { return "Stacked"; }

    @Override public boolean themed() { return false; }

    @Override
    public View build(Context ui, Theme theme, List<ShellFeature> features, ShellHost host) {
        float density = ui.getResources().getDisplayMetrics().density;
        LinearLayout root = new LinearLayout(ui);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(ui.getColor(R.color.vr_panel_bg));
        int pad = Math.round(16 * density);
        root.setPadding(pad, pad, pad, pad);
        for (ShellFeature feature : features) {
            if (!feature.title().isEmpty()) {   // an empty title: no heading (the toast slot)
                TextView heading = new TextView(ui);
                heading.setText(feature.title());
                heading.setTextColor(ui.getColor(R.color.vr_text_primary));
                heading.setTextSize(18);
                heading.setPadding(0, Math.round(8 * density), 0, Math.round(8 * density));
                root.addView(heading);
            }
            View v = feature.createView(host, root);
            root.addView(v, feature.fillsSpace()
                    ? new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
                    : new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        if (theme != Themes.DAYLIGHT) ThemeApply.apply(root, theme);
        return root;
    }
}
