package io.github.bubbagum88.questshell;

import android.app.Presentation;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.os.Bundle;
import android.os.IBinder;
import android.util.Log;
import android.view.Surface;
import android.view.View;
import android.view.ViewTreeObserver;

import io.github.bubbagum88.questshell.core.PanelEnvironment;
import io.github.bubbagum88.questshell.core.PanelInput;
import io.github.bubbagum88.questshell.core.PanelLink;
import io.github.bubbagum88.questshell.core.ShellFeature;
import io.github.bubbagum88.questshell.core.ShellScreen;

import java.util.List;

/**
 * Betta as a VrShell panel service (spec 11): the form SystemUX's screens
 * take, and so the form Betta needs to stand in for them. VrShell binds it,
 * takes our messenger from onBind and sends message 2 with the socket and
 * #main's surface. A service has no window, so we make a private virtual
 * display on #main's surface and show a Presentation on it; Android then
 * draws into #main for us (one producer, unlike 0.17's crash).
 *
 * <p>Shows Betta's screen ({@link ShellScreen}); VrShell's inputFrame
 * commands become touches on it ({@link PanelInput}). Logs under
 * Betta/PanelSvc and Betta/PanelInput.
 *
 * <p>Each SystemUX panel stub (systemux flavor) picks what it shows by
 * overriding {@link #features()}; one that shows nothing keeps #main hidden,
 * so VrShell draws no empty frame for it.
 */
public class PanelService extends Service implements PanelLink.Listener {
    private static final String TAG = "Betta/PanelSvc";

    private PanelLink link;
    private VirtualDisplay display;
    private Presentation presentation;
    private ShellScreen screen;
    private PanelInput input;

    protected int getDefaultWidth() {
        return PanelLink.DEFAULT_WIDTH;
    }
    protected int getDefaultHeight() {
        return PanelLink.DEFAULT_HEIGHT;
    }

    /** What this panel shows; empty for none. Betta's own panel: everything. */
    protected List<ShellFeature> features() {
        return Features.create();
    }

    @Override
    public IBinder onBind(Intent intent) {
        Log.i(TAG, "bound: " + intent);
        if (link == null) {
            link = new PanelLink(this);
            link.setDefaultSize(getDefaultWidth(), getDefaultHeight());
            link.setListener(this);
            link.setMainVisible(!features().isEmpty());
        }
        return link.binder();
    }

    @Override
    public void onMainSurface(Surface surface, PanelEnvironment environment) {
        hide();
        final List<ShellFeature> shown = features();
        if (shown.isEmpty()) {
            Log.i(TAG, getClass().getName() + ": no Betta screen for this panel yet; #main stays hidden");
            return;
        }
        int width = environment != null && environment.widthPx > 0 ? environment.widthPx : getDefaultWidth();
        int height = environment != null && environment.heightPx > 0 ? environment.heightPx : getDefaultHeight();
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
            final int w = width, h = height;
            presentation = new Presentation(this, display.getDisplay()) {
                @Override
                protected void onCreate(Bundle state) {
                    super.onCreate(state);
                    // Betta's screen: views in the presentation, apps started
                    // from the service so they open on the headset's display.
                    screen = new ShellScreen(getContext(), PanelService.this, shown);
                    screen.setRouter(route -> {
                        if (link != null && route != null && route.startsWith("systemux://")) {
                            try {
                                String json = new org.json.JSONObject()
                                        .put("componentName", route)
                                        .put("timestamp", System.currentTimeMillis())
                                        .put("skipDestinationUi", false)
                                        .toString();
                                link.sendCommand("launch " + json);
                                return;
                            } catch (org.json.JSONException ignored) {}
                        }
                        BettaPanels.router(getContext(), PanelService.this).accept(route);
                    });
                    screen.setAppLauncher(app -> {
                        if (link != null) {
                            try {
                                String target = app.launchIntent != null && app.launchIntent.getComponent() != null
                                        ? app.launchIntent.getComponent().flattenToShortString()
                                        : app.packageName;
                                String json = new org.json.JSONObject()
                                        .put("componentName", target)
                                        .put("timestamp", System.currentTimeMillis())
                                        .put("skipDestinationUi", false)
                                        .toString();
                                link.sendCommand("launch " + json);
                            } catch (org.json.JSONException e) {
                                throw new IllegalStateException("Failed to build launch JSON", e);
                            }
                        }
                    });
                    screen.setCommandSender(commands -> {
                        if (link != null) link.sendCommand(commands);
                    });
                    setContentView(screen.view());
                    // What VrShell opened this panel for (a settings page, say).
                    if (environment != null) screen.onLink(environment.link);
                    input = new PanelInput(getWindow().getDecorView(), w, h);
                    screen.onShow();
                }
            };
            presentation.show();
            Log.i(TAG, "presentation shown");
            // Show #main once a frame has actually been committed to the
            // surface (stock's "loading complete"). The earlier signal was a
            // per-draw ViewTreeObserver.OnDrawListener added after show(): it
            // fires only while the tree keeps drawing, so a heavy static
            // screen whose one first draw slipped past it never called
            // contentReady and stayed hidden. On the headset (2026-12-05
            // betta-mode test) this was the dock (AnytimeUI) panel: it sent
            // the hidden bring-up (layerVisibility #main 0) but never
            // "loading complete", while the light note panels happened to
            // fire and showed. registerFrameCommitCallback (API 29, == our
            // minSdk) fires exactly once after the next frame is committed to
            // the display; posting past show() so the decor is attached and
            // its observer alive, then invalidating, guarantees that frame is
            // scheduled even for a screen that would otherwise draw only once.
            final View decor = presentation.getWindow().getDecorView();
            decor.post(() -> {
                ViewTreeObserver vto = decor.getViewTreeObserver();
                if (vto == null || !vto.isAlive()) {
                    // No live observer to hang a frame callback on: the window
                    // is already gone or never attached; show now rather than
                    // leave #main hidden forever.
                    if (link != null) link.contentReady();
                    return;
                }
                vto.registerFrameCommitCallback(() -> {
                    if (link != null) link.contentReady();
                });
                decor.invalidate();
            });
        } catch (RuntimeException e) {
            Log.w(TAG, "can't show the presentation", e);
        }
    }

    protected void sendCommand(String... commands) {
        if (link != null) link.sendCommand(commands);
    }

    @Override
    public void onCommand(String command) {
        if (input != null) input.onCommand(command);
    }

    private void hide() {
        if (input != null) {
            input.cancel();
            input = null;
        }
        if (screen != null) {
            screen.onHide();
            screen.destroy();
            screen = null;
        }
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
