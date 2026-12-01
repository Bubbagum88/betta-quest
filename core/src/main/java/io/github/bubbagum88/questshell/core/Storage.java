package io.github.bubbagum88.questshell.core;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Where Betta keeps its preferences. The normal app keeps its old file names
 * (so pins and settings survive updates). The system build that takes Meta's
 * {@code com.oculus.systemux} package shares a data folder with Meta's own
 * SystemUX files, so it prefixes every file with {@code betta_}: the Magisk
 * module deletes exactly {@code shared_prefs/betta_*.xml} and {@code app_betta/}
 * when Meta's SystemUX is put back (magisk/README.md, "Contract").
 */
public final class Storage {
    public static final String SYSTEMUX_PACKAGE = "com.oculus.systemux";

    private Storage() {}

    /** The preference file name for {@code name} in this build. */
    public static String prefsName(String packageName, String name) {
        return SYSTEMUX_PACKAGE.equals(packageName) ? "betta_" + name : name;
    }

    public static SharedPreferences prefs(Context context, String name) {
        return context.getSharedPreferences(prefsName(context.getPackageName(), name), Context.MODE_PRIVATE);
    }
}
