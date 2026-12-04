package io.github.bubbagum88.questshell;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;

/**
 * Betta opened as a VrShell panel activity hands over to {@link PanelService}
 * and closes.
 *
 * <p>Why: as a reprojected panel activity (0.16 to 0.26) Betta's window was
 * drawn on VrShell's VrDesktopDisplay and VrShell showed #main as visible,
 * yet isaac saw an empty frame every time (r88 step 2 logcat: window laid
 * out and drawn at 1024x640 on display 70, "#main" visible, no rejected
 * command). The panel service draws Betta's screen into #main through a
 * virtual display of its own and showed it on the headset in 0.25. So the
 * service is the one panel path; this activity only redirects to it.
 *
 * <p>The hand-over is the launch VrShell already accepts by hand (spec 17):
 * the {@code com.oculus.vrshell.intent.action.LAUNCH} broadcast to
 * {@code ShellControlBroadcastReceiver} with {@code PKG/CLS} as data. Its
 * receiver is exported with no permission (meta-os/ipc-interfaces.md).
 */
public class PanelActivity extends Activity {
    private static final String TAG = "Betta/PanelWin";
    static final String VRSHELL = "com.oculus.vrshell";
    static final String VRSHELL_LAUNCH = "com.oculus.vrshell.intent.action.LAUNCH";
    static final String VRSHELL_RECEIVER = "com.oculus.vrshell.ShellControlBroadcastReceiver";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        handOver();
        finish();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handOver();
        finish();
    }

    /** The broadcast that asks VrShell to open Betta's panel service. */
    static Intent serviceLaunch(String packageName) {
        return new Intent(VRSHELL_LAUNCH)
                .setComponent(new ComponentName(VRSHELL, VRSHELL_RECEIVER))
                .setData(Uri.parse(packageName + "/" + PanelService.class.getName()));
    }

    private void handOver() {
        Intent launch = serviceLaunch(getPackageName());
        Log.i(TAG, "panel activity hands over to the panel service: " + launch.getData());
        sendBroadcast(launch);
    }
}
