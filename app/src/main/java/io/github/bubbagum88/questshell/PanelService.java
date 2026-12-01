package io.github.bubbagum88.questshell;

import android.app.Presentation;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.Surface;
import android.widget.TextView;

import io.github.bubbagum88.questshell.core.PanelEnvironment;
import io.github.bubbagum88.questshell.core.PanelLink;

/**
 * Betta as a VrShell panel service (spec 11): the form SystemUX's screens
 * take, and so the form Betta needs to stand in for them. VrShell binds it,
 * takes our messenger from onBind and sends message 2 with the socket and
 * #main's surface. A service has no window, so we make a private virtual
 * display on #main's surface and show a Presentation on it; Android then
 * draws into #main for us (one producer, unlike 0.17's crash).
 *
 * <p>Shows plain test content (a title and a clock) until it is seen on the
 * headset; logs under Betta/PanelSvc.
 */
public class PanelService extends Service implements PanelLink.Listener {
    private static final String TAG = "Betta/PanelSvc";

    private final Handler main = new Handler(Looper.getMainLooper());
    private PanelLink link;
    private VirtualDisplay display;
    private Presentation presentation;
    private TextView clock;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (clock == null) return;
            clock.setText(android.text.format.DateFormat.format("HH:mm:ss", System.currentTimeMillis()));
            main.postDelayed(this, 1000);
        }
    };

    @Override
    public IBinder onBind(Intent intent) {
        Log.i(TAG, "bound: " + intent);
        if (link == null) {
            link = new PanelLink(this);
            link.setListener(this);
        }
        return link.binder();
    }

    @Override
    public void onMainSurface(Surface surface, PanelEnvironment environment) {
        hide();
        int width = environment != null && environment.widthPx > 0 ? environment.widthPx : PanelLink.DEFAULT_WIDTH;
        int height = environment != null && environment.heightPx > 0 ? environment.heightPx : PanelLink.DEFAULT_HEIGHT;
        int density = environment != null ? environment.density : 160;
        DisplayManager dm = (DisplayManager) getSystemService(Context.DISPLAY_SERVICE);
        try {
            display = dm.createVirtualDisplay("BettaPanel", width, height, density, surface, 0);
        } catch (RuntimeException e) {
            Log.w(TAG, "can't make the panel display", e);
            return;
        }
        Log.i(TAG, "panel display " + display.getDisplay().getDisplayId() + " " + width + "x" + height
                + " @" + density + " on #main");
        try {
            presentation = new Presentation(this, display.getDisplay()) {
                @Override
                protected void onCreate(Bundle state) {
                    super.onCreate(state);
                    android.widget.LinearLayout root = new android.widget.LinearLayout(getContext());
                    root.setOrientation(android.widget.LinearLayout.VERTICAL);
                    root.setGravity(Gravity.CENTER);
                    root.setBackgroundColor(0xFF1E3A5F);
                    TextView name = new TextView(getContext());
                    name.setText("Betta panel service");
                    name.setTextColor(Color.WHITE);
                    name.setTextSize(48);
                    name.setGravity(Gravity.CENTER);
                    root.addView(name);
                    clock = new TextView(getContext());
                    clock.setTextColor(Color.WHITE);
                    clock.setTextSize(40);
                    clock.setGravity(Gravity.CENTER);
                    root.addView(clock);
                    setContentView(root);
                }
            };
            presentation.show();
            Log.i(TAG, "presentation shown");
            main.post(tick);
        } catch (RuntimeException e) {
            Log.w(TAG, "can't show the presentation", e);
        }
    }

    private void hide() {
        main.removeCallbacks(tick);
        clock = null;
        if (presentation != null) {
            presentation.dismiss();
            presentation = null;
        }
        if (display != null) {
            display.release();
            display = null;
        }
    }

    @Override
    public boolean onUnbind(Intent intent) {
        Log.i(TAG, "unbound");
        hide();
        if (link != null) {
            link.close();
            link = null;
        }
        return false;
    }

    @Override
    public void onDestroy() {
        hide();
        if (link != null) link.close();
        super.onDestroy();
    }
}
