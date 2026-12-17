package io.github.bubbagum88.questshell.settings;

import android.app.AlertDialog;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;

import io.github.bubbagum88.questshell.core.HomeEnvironments;
import io.github.bubbagum88.questshell.core.MetaPreferences;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Homes: choose the room Betta Home (and Meta's own home, while it still
 * draws one) shows. The list follows spec 50: every installed package that
 * is a home by {@link HomeEnvironments#isHome}, plus Betta's own dome, which
 * needs no package. No account and no store. Choosing writes Meta's
 * {@code environment_selected} key through root, so Meta's Settings page and
 * Betta Home read the same choice.
 */
final class HomesSection extends RootSection {
    @Override public String title() { return "Homes"; }
    @Override String tool() { return MetaPreferences.TOOL; }
    @Override String missingToolText() {
        return "This firmware has no oculuspreferences, so the chosen home can't be read or set here.";
    }
    @Override String statusCommand() {
        return MetaPreferences.getCommand(HomeEnvironments.KEY_SELECTED, HomeEnvironments.KEY_DEFAULT);
    }
    @Override Map<String, String> parse(String output) { return MetaPreferences.parse(output); }

    @Override
    void fill(Context context, LinearLayout box, Map<String, String> status) {
        String selected = status.get(HomeEnvironments.KEY_SELECTED);
        String defaultValue = status.get(HomeEnvironments.KEY_DEFAULT);
        String active = HomeEnvironments.activePackage(selected, defaultValue);
        box.addView(Ui.text(context, "Pick the room behind your windows. Betta's own dome is always there; "
                + "any home you install on this headset (a package with scene.zip) shows up below."));

        box.addView(row(context, "Betta dome", active == null,
                "Use Betta's own dome", () -> run(HomeEnvironments.resetCommand())));
        PackageManager pm = context.getPackageManager();
        for (String pkg : HomeEnvironments.homes(installed(pm))) {
            boolean on = pkg.equals(active);
            LinearLayout line = row(context, label(pm, pkg), on, "Use this home",
                    () -> run(HomeEnvironments.selectCommand(pkg)));
            String removal = HomeEnvironments.safeUninstallCommand(pkg, selected, defaultValue);
            if (removal != null) {
                Button remove = new Button(context);
                Ui.styleButton(remove, false);
                remove.setText("Uninstall");
                remove.setOnClickListener(v -> new AlertDialog.Builder(context)
                        .setMessage("Uninstall " + label(pm, pkg) + "?")
                        .setPositiveButton("Uninstall", (d, w) -> run(removal))
                        .setNegativeButton("Cancel", null)
                        .show());
                line.addView(remove);
            }
            box.addView(line);
        }
        box.addView(Ui.text(context, "\nA home you add on your own can be any app named "
                + "com.oculus.environment.prod.<name> that holds assets/scene.zip, or one that declares "
                + "com.oculus.environmentVersion. Betta Home draws its own dome until it can load the "
                + "chosen scene; Meta's renderer draws whichever you pick."));
    }

    private LinearLayout row(Context context, String name, boolean active, String action, Runnable apply) {
        LinearLayout line = new LinearLayout(context);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.addView(Ui.text(context, name + (active ? "  (in use)" : "") + "  "));
        if (!active) {
            Button use = new Button(context);
            Ui.styleButton(use, false);
            use.setText(action);
            use.setOnClickListener(v -> apply.run());
            line.addView(use);
        }
        return line;
    }

    private static String label(PackageManager pm, String pkg) {
        try {
            return String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)));
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    /** Only packages that can be homes are opened: by meta-data, or by stock name. */
    private static List<HomeEnvironments.Candidate> installed(PackageManager pm) {
        List<HomeEnvironments.Candidate> out = new ArrayList<>();
        for (PackageInfo info : pm.getInstalledPackages(PackageManager.GET_META_DATA)) {
            ApplicationInfo app = info.applicationInfo;
            if (app == null) continue;
            Bundle meta = app.metaData;
            int version = meta == null ? 0 : meta.getInt(HomeEnvironments.META_VERSION, 0);
            boolean stockName = info.packageName.startsWith("com.oculus.environment.prod.")
                    || info.packageName.startsWith("com.meta.environment.prod.");
            if (version < 1 && !stockName) continue;
            out.add(new HomeEnvironments.Candidate(info.packageName, version, hasScene(pm, info.packageName)));
        }
        return out;
    }

    private static boolean hasScene(PackageManager pm, String pkg) {
        try {
            String[] assets = pm.getResourcesForApplication(pkg).getAssets().list("");
            if (assets != null) for (String a : assets) if (a.equals("scene.zip")) return true;
        } catch (Exception ignored) {
            // not readable: not a home we can list
        }
        return false;
    }
}
