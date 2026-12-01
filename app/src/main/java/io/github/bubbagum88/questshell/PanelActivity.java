package io.github.bubbagum88.questshell;

import android.content.Intent;
import android.os.Bundle;

import android.view.Surface;

import io.github.bubbagum88.questshell.core.PanelEnvironment;
import io.github.bubbagum88.questshell.core.PanelLink;
import io.github.bubbagum88.questshell.core.PanelSurfaceDrawer;

/**
 * Betta as a VrShell panel instead of a 2D window (plan step 2, spec 11).
 * The same screen as {@link MainActivity}; the manifest marks it as a
 * {@code reprojected} panel activity, so Android draws it into VrShell's
 * surface; on the headset that surface stayed empty, so Betta also draws its
 * screen into VrShell's #main surface itself ({@link PanelSurfaceDrawer}),
 * as a panel service will have to. Opened with {@code am start -n
 * io.github.bubbagum88.betta/io.github.bubbagum88.questshell.PanelActivity};
 * any startActivity of it becomes a panel launch (spec 11). Experimental:
 * not tried on a headset.
 */
public class PanelActivity extends MainActivity implements PanelLink.Listener {
    private PanelLink link;
    private PanelSurfaceDrawer drawer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        link = new PanelLink(this);
        link.setListener(this);
        link.connect(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (PanelLink.isPanelLaunch(intent)) {
            stopDrawing();
            link.close();
            link.connect(intent);
        }
    }

    @Override
    public void onMainSurface(Surface surface, PanelEnvironment environment) {
        stopDrawing();
        int width = environment == null ? 0 : environment.widthPx;
        int height = environment == null ? 0 : environment.heightPx;
        drawer = new PanelSurfaceDrawer(getWindow().getDecorView(), surface, width, height);
        drawer.start();
    }

    private void stopDrawing() {
        if (drawer != null) {
            drawer.stop();
            drawer = null;
        }
    }

    @Override
    protected void onDestroy() {
        stopDrawing();
        link.close();
        super.onDestroy();
    }
}
