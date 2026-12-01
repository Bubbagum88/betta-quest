package io.github.bubbagum88.betta.xrprobe;

import android.app.Activity;
import android.content.pm.ApplicationInfo;
import android.os.Bundle;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Runs the native probe once, writes the report to
 * Android/data/io.github.bubbagum88.betta.xrprobe/files/xr-probe.txt and to
 * logcat (tag BettaXrProbe), then closes.
 */
public class ProbeActivity extends Activity {
    static final String TAG = "BettaXrProbe";

    static { System.loadLibrary("xrprobe"); }

    /** Returns the whole report as text. Never throws; errors are in the text. */
    static native String probe(Activity activity);

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        StringBuilder r = new StringBuilder();
        ApplicationInfo ai = getApplicationInfo();
        // How Android sees this install: the runtime's isSystemApp is probably
        // based on one of these (not read yet), so log them next to its answer.
        r.append("package ").append(getPackageName()).append('\n');
        r.append("sourceDir ").append(ai.sourceDir).append('\n');
        r.append("FLAG_SYSTEM ").append((ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0).append('\n');
        r.append("FLAG_UPDATED_SYSTEM_APP ")
                .append((ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0).append('\n');
        r.append("uid ").append(ai.uid).append('\n');
        r.append(probe(this));

        for (String line : r.toString().split("\n")) Log.i(TAG, line);
        try (FileOutputStream out = new FileOutputStream(new File(getExternalFilesDir(null), "xr-probe.txt"))) {
            out.write(r.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            Log.e(TAG, "could not write report", e);
        }
        finish();
    }
}
