package io.github.bubbagum88.questshell.settings;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;

import io.github.bubbagum88.questshell.core.Layouts;
import io.github.bubbagum88.questshell.core.ShellLayout;
import io.github.bubbagum88.questshell.core.Theme;
import io.github.bubbagum88.questshell.core.Themes;

/** Display › Appearance: the layout (arrangement) and the theme (skin), picked separately. */
final class AppearanceSection implements SettingsSection {
    @Override public String title() { return "Appearance"; }

    @Override
    public View createView(Context context) {
        LinearLayout box = Ui.column(context);

        java.util.List<ShellLayout> layouts = Layouts.all();
        RootOptions.Option[] layoutOptions = new RootOptions.Option[layouts.size()];
        int layoutSelected = -1;
        String layoutId = Layouts.current(context).id();
        for (int i = 0; i < layouts.size(); i++) {
            layoutOptions[i] = new RootOptions.Option(layouts.get(i).name(), layouts.get(i).id());
            if (layouts.get(i).id().equals(layoutId)) layoutSelected = i;
        }
        box.addView(Ui.choice(context, "Layout", layoutOptions, layoutSelected,
                id -> Layouts.set(context, Layouts.byId(id))));

        java.util.List<Theme> themes = Themes.all();
        RootOptions.Option[] themeOptions = new RootOptions.Option[themes.size()];
        int themeSelected = -1;
        String themeId = Themes.current(context).id;
        for (int i = 0; i < themes.size(); i++) {
            themeOptions[i] = new RootOptions.Option(themes.get(i).name, themes.get(i).id);
            if (themes.get(i).id.equals(themeId)) themeSelected = i;
        }
        box.addView(Ui.choice(context, "Theme", themeOptions, themeSelected,
                id -> Themes.set(context, Themes.byId(id))));

        box.addView(Ui.text(context, "\nThe layout arranges the system surfaces; the theme sets "
                + "colours and shapes. Applies the next time Betta's panel opens."));
        return box;
    }
}
