package io.github.bubbagum88.questshell;

import android.app.Presentation;
import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.ColorDrawable;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Surface;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.WindowManager;

import org.json.JSONException;
import org.json.JSONObject;

import io.github.bubbagum88.questshell.contextmenu.ContextMenuFeature;
import io.github.bubbagum88.questshell.core.ContextMenuHub;
import io.github.bubbagum88.questshell.core.PanelEnvironment;
import io.github.bubbagum88.questshell.core.PanelInput;
import io.github.bubbagum88.questshell.core.ShellScreen;
import io.github.bubbagum88.questshell.core.StereoLayout;
import io.github.bubbagum88.questshell.core.StereoMode;
import io.github.bubbagum88.questshell.core.VrDepth;

import java.util.Collections;
import java.util.Locale;

/** Renders ContextMenuFeature onto an extra VrShell layer of the host PanelService. */
final class ContextMenuLayer {
    static final String LAYER = "draggable";
    private static final int WIDTH = 340;
    private static final int HEIGHT = 460;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final PanelService panel;
    private Surface surface;
    private int density = 160;
    private VirtualDisplay display;
    private Presentation presentation;
    private ShellScreen screen;
    private PanelInput input;
    private boolean showing;
    private boolean seenRelease;
    private boolean swallowMainUntilRelease;
    private int showGen;

    ContextMenuLayer(PanelService panel) {
        this.panel = panel;
    }

    void setSurface(Surface surface, PanelEnvironment env) {
        this.surface = surface;
        if (env != null && env.density > 0) this.density = env.density;
    }

    boolean isAvailable() {
        return surface != null;
    }

    boolean onCommand(String command) {
        if (command == null) return false;
        if (input != null) input.onCommand(command);

        if (swallowMainUntilRelease && command.startsWith("layeredInput " + PanelInput.MAIN_LAYER + " ")) {
            String[] parts = command.split(" ");
            if (parts.length >= 5) {
                try {
                    if (Long.parseLong(parts[4]) == 0) swallowMainUntilRelease = false;
                } catch (NumberFormatException ignored) {}
            }
            return true;
        }

        if (!showing) return false;

        if ("barVisibility 0".equals(command) || "background".equals(command)) {
            hide();
            return false;
        }
        if (command.startsWith("focusStateChanged ")) {
            if (command.contains("\"inputFocus\":false")) hide();
            return false;
        }
        if (command.startsWith("layeredInput ")) {
            String[] parts = command.split(" ");
            if (parts.length >= 5) {
                try {
                    long buttons = Long.parseLong(parts[4]);
                    boolean pressed = (Long.parseLong(parts[4]) & PanelInput.ACTION_BUTTONS) != 0;
                    if (!pressed) {
                        seenRelease = true;
                    } else if (seenRelease && PanelInput.MAIN_LAYER.equals(parts[1])) {
                        swallowMainUntilRelease = true;
                        hide();
                        return true;
                    }
                } catch (NumberFormatException ignored) {}
            }
        }
        return false;
    }

    void show(View anchor) {
        if (surface == null) return;
        showing = true;
        seenRelease = false;
        swallowMainUntilRelease = false;

        int tx = 0, ty = 0;
        if (anchor != null) {
            View root = anchor.getRootView();
            int rw = root.getWidth(), rh = root.getHeight();
            if (rw > 0 && rh > 0) {
                int[] loc = new int[2];
                anchor.getLocationInWindow(loc);
                float cx = loc[0] + anchor.getWidth() / 2f;
                float cy = loc[1] + anchor.getHeight() / 2f;
                int maxTx = Math.max(0, (rw - WIDTH) / 2);
                if (rh < 140) {
                    tx = Math.max(-maxTx, Math.min(maxTx, -Math.round(cx - rw / 2f)));
                    ty = rh / 2 + HEIGHT / 2 + 12;
                } else {
                    float targetX = cx < rw / 2f
                            ? cx + anchor.getWidth() / 2f + WIDTH / 2f + 12
                            : cx - anchor.getWidth() / 2f - WIDTH / 2f - 12;
                    tx = Math.max(-maxTx, Math.min(maxTx, -Math.round(targetX - rw / 2f)));
                    int maxTy = Math.max(0, (rh - HEIGHT) / 2);
                    ty = Math.max(-maxTy, Math.min(maxTy, Math.round(rh / 2f - cy)));
                }
            }
        }

        if (display == null) {
            DisplayManager dm = (DisplayManager) panel.getSystemService(Context.DISPLAY_SERVICE);
            display = dm.createVirtualDisplay("BettaContextMenu", WIDTH, HEIGHT, density, null, 0);
            presentation = new Presentation(panel, display.getDisplay()) {
                @Override
                protected void onCreate(Bundle savedInstanceState) {
                    super.onCreate(savedInstanceState);
                    if (getWindow() != null) {
                        getWindow().setFormat(PixelFormat.TRANSLUCENT);
                        getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                        getWindow().getDecorView().setBackgroundColor(Color.TRANSPARENT);
                    }
                    screen = new ShellScreen(getContext(), panel,
                            Collections.singletonList(new ContextMenuFeature()));
                    screen.setAppLauncher(panel::launchApp);
                    screen.setRouter(route -> panel.openRoute(getContext(), route));
                    screen.setCommandSender(commands -> {
                        for (String c : commands) {
                            if ("quitAndHide".equals(c)) main.post(this::hide);
                            else panel.sendCommand(c);
                        }
                    });
                    View content = VrDepth.isStereoEnabled(panel)
                            ? new StereoLayout(getContext(), screen.view())
                            : screen.view();
                    setContentView(content);
                    input = new PanelInput(getWindow().getDecorView(), WIDTH, HEIGHT, LAYER);
                    screen.onShow();
                }
            };
        }

        String layerParent;
        try {
            layerParent = new JSONObject()
                    .put("child", new JSONObject().put("layer", LAYER).put("order", 0))
                    .put("parent", new JSONObject().put("type", "layer").put("layer", PanelInput.MAIN_LAYER))
                    .toString();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }

        int stereo = VrDepth.isStereoEnabled(panel) ? StereoMode.TOP_BOTTOM.value : StereoMode.MONO.value;
        panel.sendCommand(
                "layerVisibility " + LAYER + " 0",
                "layerResize " + LAYER + " " + WIDTH + " " + HEIGHT + " 1 " + stereo,
                "layerHittestable " + LAYER + " 1",
                "layerCursor " + LAYER + " 1 default",
                String.format(Locale.US, "layerTranslateInPanelSpace %s %d %d", LAYER, tx, ty),
                "layerScaleDensity " + LAYER + " 1.000000",
                "layerParent " + layerParent,
                "cursor 1.0");

        display.setSurface(surface);
        if (!presentation.isShowing()) presentation.show();
        if (screen != null) screen.onShow();

        View decor = presentation.getWindow() != null ? presentation.getWindow().getDecorView() : null;
        if (decor == null) {
            panel.showLayer(LAYER);
            return;
        }
        final int gen = ++showGen;
        decor.post(() -> {
            if (gen != showGen) return;
            ViewTreeObserver vto = decor.getViewTreeObserver();
            if (vto == null || !vto.isAlive()) {
                panel.showLayer(LAYER);
                return;
            }
            vto.registerFrameCommitCallback(() -> {
                if (gen == showGen) panel.showLayer(LAYER);
            });
            decor.invalidate();
        });
    }

    void hide() {
        showing = false;
        showGen++;
        main.removeCallbacksAndMessages(null);
        if (input != null) input.cancel();
        if (screen != null) screen.onHide();
        ContextMenuHub.clear();
        panel.sendCommand(
                "layerHittestable " + LAYER + " 0",
                "layerVisibility " + LAYER + " 0");
        if (presentation != null && presentation.isShowing()) presentation.hide();
        if (display != null) display.setSurface(null);
    }

    void destroy() {
        showing = false;
        showGen++;
        if (input != null) { input.cancel(); input = null; }
        if (screen != null) { screen.destroy(); screen = null; }
        if (presentation != null) { presentation.dismiss(); presentation = null; }
        if (display != null) { display.setSurface(null); display.release(); display = null; }
        surface = null;
    }
}
