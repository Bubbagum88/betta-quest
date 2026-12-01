package io.github.bubbagum88.betta.home;

import android.app.Activity;
import android.os.Bundle;

/**
 * Betta Home: step 2 of the VrShell rewrite plan. An ordinary VR app with a
 * room, a laser pointer and one Betta panel. Meta's home is untouched: quit
 * (or the Oculus button) returns to it.
 */
public class HomeActivity extends Activity {
    private HomeRenderer renderer;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        renderer = new HomeRenderer(this);
        renderer.start();
    }

    @Override protected void onDestroy() {
        if (renderer != null) renderer.stopAndJoin();
        super.onDestroy();
    }
}
