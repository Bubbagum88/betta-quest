package io.github.bubbagum88.questshell;

import android.content.Intent;
import android.os.Bundle;

import io.github.bubbagum88.questshell.core.PanelLink;

/**
 * Betta as a VrShell panel instead of a 2D window (plan step 2, spec 11).
 * The same screen as {@link MainActivity}; the manifest marks it as a
 * {@code reprojected} panel activity, so Android draws it into VrShell's
 * surface. Opened with {@code am start -n
 * io.github.bubbagum88.betta/io.github.bubbagum88.questshell.PanelActivity};
 * any startActivity of it becomes a panel launch (spec 11). Experimental:
 * not tried on a headset.
 */
public class PanelActivity extends MainActivity {
    private PanelLink link;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        link = new PanelLink(this);
        link.connect(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (PanelLink.isPanelLaunch(intent)) {
            link.close();
            link.connect(intent);
        }
    }

    @Override
    protected void onDestroy() {
        link.close();
        super.onDestroy();
    }
}
