package io.github.bubbagum88.questshell.settings;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.LinearLayout;

import io.github.bubbagum88.questshell.core.Helper;

/**
 * About: the Lineage build, Android and security patch versions, the model
 * and Betta's own version (spec 27). Updates are not offered here: this build
 * is flashed (spec 27, software update shows versions only).
 */
final class AboutSection implements SettingsSection {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    @Override public String title() { return "About"; }

    @Override
    public View createView(Context context) {
        LinearLayout box = Ui.column(context);
        box.addView(Ui.text(context, "Reading..."));
        String betta = bettaVersion(context);
        new Thread(() -> {
            String[] answers = Helper.requestAll(context, AboutText.commands());
            MAIN.post(() -> {
                box.removeAllViews();
                box.addView(Ui.text(context, AboutText.lines(answers, betta)));
                if (answers == null) {
                    box.addView(Ui.text(context, "\nBetta's root helper didn't answer, so the system versions are unknown."));
                }
            });
        }, "betta-about").start();
        return box;
    }

    private static String bettaVersion(Context context) {
        try {
            android.content.pm.PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            return info.versionName + " (" + info.getLongVersionCode() + ")";
        } catch (Exception e) {
            return null;
        }
    }
}
