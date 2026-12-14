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

import io.github.bubbagum88.questshell.core.AppEntry;
import io.github.bubbagum88.questshell.core.PanelEnvironment;
import io.github.bubbagum88.questshell.core.PanelInput;
import io.github.bubbagum88.questshell.core.PanelLink;
import io.github.bubbagum88.questshell.core.ShellFeature;
import io.github.bubbagum88.questshell.core.ShellScreen;
import io.github.bubbagum88.questshell.core.StereoLayout;
import io.github.bubbagum88.questshell.core.StereoMode;
import io.github.bubbagum88.questshell.core.Storage;
import io.github.bubbagum88.questshell.core.VrDepth;

import java.util.List;
import java.util.Map;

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
    private Surface mainSurface;
    private Presentation presentation;
    private ShellScreen screen;
    private PanelInput input;
    private final List<String> pendingCommands = new java.util.ArrayList<>();
    private String pendingLink;
    private ContextMenuLayer contextMenuLayer;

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
            link.setMainStereo(VrDepth.isStereoEnabled(this) ? StereoMode.TOP_BOTTOM : StereoMode.MONO);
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
        mainSurface = surface;
        pendingLink = environment != null ? environment.link : null;
        int width = environment != null && environment.widthPx > 0 ? environment.widthPx : getDefaultWidth();
        int height = environment != null && environment.heightPx > 0 ? environment.heightPx : getDefaultHeight();
        int density = environment != null ? environment.density : 160;
        DisplayManager dm = (DisplayManager) getSystemService(Context.DISPLAY_SERVICE);
        try {
            display = dm.createVirtualDisplay("BettaPanel", width, height, density, null, 0);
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
                    if (getWindow() != null) {
                        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
                        getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                    }
                    // Betta's screen: views in the presentation, apps started
                    // from the service so they open on the headset's display.
                    screen = new ShellScreen(getContext(), PanelService.this, shown);
                    screen.setRouter(route -> openRoute(getContext(), route));
                    screen.setContextMenuHandler((anchor, menu) -> launchContextMenu(anchor));
                    screen.setAppLauncher(PanelService.this::launchApp);
                    screen.setCommandSender(commands -> {
                        if (link != null) link.sendCommand(commands);
                    });
                    View content = VrDepth.isStereoEnabled(PanelService.this)
                            ? new StereoLayout(getContext(), screen.view())
                            : screen.view();
                    setContentView(content);
                    if (pendingLink != null) screen.onLink(pendingLink);
                    input = new PanelInput(getWindow().getDecorView(), w, h);
                    screen.onShow();
                    for (String cmd : pendingCommands) {
                        screen.onCommand(cmd);
                    }
                    pendingCommands.clear();
                }
            };
        } catch (RuntimeException e) {
            Log.w(TAG, "can't show the presentation", e);
        }
    }

    @Override
    public void onExtraSurfaces(Map<String, Surface> extra, PanelEnvironment environment) {
        Surface s = extra.get(ContextMenuLayer.LAYER);
        if (s != null) {
            if (contextMenuLayer == null) contextMenuLayer = new ContextMenuLayer(this);
            contextMenuLayer.setSurface(s, environment);
        }
    }

    void openRoute(Context ui, String route) {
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
        BettaPanels.router(ui, this).accept(route);
    }

    void launchApp(AppEntry app) {
        if (link == null) return;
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

    private void launchContextMenu(View anchor) {
        if (contextMenuLayer != null && contextMenuLayer.isAvailable()) {
            contextMenuLayer.show(anchor);
            return;
        }
        String cls = Storage.SYSTEMUX_PACKAGE.equals(getPackageName())
                ? "com.oculus.panelapp.appmenu.AppMenuPanelService"
                : ContextMenuPanelService.class.getName();
        Intent launch = new Intent(PanelActivity.VRSHELL_LAUNCH)
                .setComponent(new android.content.ComponentName(
                        PanelActivity.VRSHELL, PanelActivity.VRSHELL_RECEIVER))
                .setData(android.net.Uri.parse(getPackageName() + "/" + cls));
        sendBroadcast(launch);
    }

    protected void sendCommand(String... commands) {
        if (link != null) link.sendCommand(commands);
    }

    protected void configureLayer(String layer, int width, int height, int shape, StereoMode stereo) {
        if (link != null) link.configureLayer(layer, width, height, shape, stereo);
    }

    protected void showLayer(String layer) {
        if (link != null) link.showLayer(layer);
    }

    protected void hideLayer(String layer) {
        if (link != null) link.hideLayer(layer);
    }

    @Override
    public void onCommand(String command) {
        if (contextMenuLayer != null && contextMenuLayer.onCommand(command)) {
            if (input != null) input.cancel();
            return;
        }
        if (input != null) input.onCommand(command);
        if (contextMenuLayer != null) contextMenuLayer.onCommand(command);
        if (command == null) return;
        if (command.startsWith("onDeepLink ")) {
            String deepLink = command.substring("onDeepLink ".length());
            if (screen != null) screen.onLink(deepLink);
            else pendingLink = deepLink;
        } else if ("foreground".equals(command) || command.startsWith("foreground ")) {
            if (screen != null) screen.reload();
        } else if (screen != null) {
            screen.onCommand(command);
        } else if (!command.startsWith("input") && !command.startsWith("layeredInput")
                && !command.startsWith("universalInput") && !"foreground".equals(command)
                && !command.startsWith("foreground ")) {
            pendingCommands.add(command);
        }
    }

    @Override
    public void onLayerConfigured() {
        if (display == null || mainSurface == null || presentation == null) return;
        if (!presentation.isShowing()) {
            display.setSurface(mainSurface);
            presentation.show();
        } else {
            display.setSurface(null);
            display.setSurface(mainSurface);
        }
        final View decor = presentation.getWindow() != null
                ? presentation.getWindow().getDecorView() : null;
        if (decor == null) {
            if (link != null) link.contentReady();
            return;
        }
        decor.post(() -> {
            ViewTreeObserver vto = decor.getViewTreeObserver();
            if (vto == null || !vto.isAlive()) {
                if (link != null) link.contentReady();
                return;
            }
            vto.registerFrameCommitCallback(() -> {
                if (link != null) link.contentReady();
            });
            decor.invalidate();
        });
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
        if (contextMenuLayer != null) {
            contextMenuLayer.destroy();
            contextMenuLayer = null;
        }
        mainSurface = null;
        pendingCommands.clear();
        pendingLink = null;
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
