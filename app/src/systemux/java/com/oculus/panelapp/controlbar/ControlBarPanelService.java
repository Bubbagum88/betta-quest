package com.oculus.panelapp.controlbar;

import android.app.Presentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.Surface;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONException;
import org.json.JSONObject;

import io.github.bubbagum88.questshell.PanelFeatures;
import io.github.bubbagum88.questshell.PanelService;
import io.github.bubbagum88.questshell.core.PanelEnvironment;
import io.github.bubbagum88.questshell.core.PanelInput;
import io.github.bubbagum88.questshell.core.ShellFeature;
import io.github.bubbagum88.questshell.core.VrButtons;
import io.github.bubbagum88.questshell.core.VrTooltips;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Draws the strip under each app window (minimize, close, etc.) on VrShell's controlbar* layers.
 */
public class ControlBarPanelService extends PanelService {
    private static final String TAG = "Betta/ControlBar";
    private static final int BAR_HEIGHT = 40;
    private static final int BAR_SHAPE = 2;

    private static final class Bar {
        final String layer;
        int width;
        VirtualDisplay display;
        Presentation presentation;
        PanelInput input;
        Button backBtn;
        TextView titleView;
        Button pinBtn;
        boolean visible;
        boolean closing;

        Bar(String layer) {
            this.layer = layer;
        }
    }

    private final Map<String, Surface> surfaces = new HashMap<>();
    private final Map<String, Bar> bars = new HashMap<>();
    private PanelEnvironment env;

    @Override
    protected List<ShellFeature> features() {
        return PanelFeatures.none();
    }

    @Override
    public void onMainSurface(Surface surface, PanelEnvironment environment) {
        env = environment;
        surfaces.put(PanelInput.MAIN_LAYER, surface);
    }

    @Override
    public void onExtraSurfaces(Map<String, Surface> extra, PanelEnvironment environment) {
        env = environment;
        surfaces.putAll(extra);
    }

    @Override
    public void onLayerConfigured() {
        for (Bar bar : bars.values()) {
            if (bar.visible && bar.width > 0) {
                configureLayer(bar.layer, bar.width, BAR_HEIGHT, BAR_SHAPE);
                showLayer(bar.layer);
            }
        }
    }

    @Override
    public void onCommand(String command) {
        if (command == null) return;
        for (Bar bar : bars.values()) {
            if (bar.input != null) bar.input.onCommand(command);
        }
        if (command.startsWith("controlBarShow ")) {
            onShowBar(command.substring("controlBarShow ".length()));
        } else if (command.startsWith("controlBarHide ")) {
            onHideBar(command.substring("controlBarHide ".length()));
        }
    }

    private void onShowBar(String json) {
        try {
            JSONObject obj = new JSONObject(json);
            String layer = obj.optString("layer", "");
            int width = Math.max(200, obj.optInt("width", 800));
            JSONObject state = obj.optJSONObject("state");
            Surface surface = surfaces.get(layer);
            if (layer.isEmpty() || surface == null) {
                Log.w(TAG, "no surface for " + layer);
                return;
            }

            Bar bar = bars.get(layer);
            boolean isNew = (bar == null);
            boolean resized = (!isNew && bar.width != width);
            if (isNew) {
                bar = new Bar(layer);
                bars.put(layer, bar);
                createBar(bar, surface, width);
            } else if (resized) {
                bar.width = width;
                int density = env != null && env.density > 0 ? env.density : 160;
                bar.display.resize(width, BAR_HEIGHT, density);
                if (bar.input != null) bar.input.setSize(width, BAR_HEIGHT);
                if (bar.titleView != null) bar.titleView.setMaxWidth(Math.round(width * 0.45f));
            }

            bar.visible = true;
            bar.closing = false;
            updateBarState(bar, state);

            if (isNew || resized) {
                configureLayer(layer, width, BAR_HEIGHT, BAR_SHAPE);
            }
            if (!bar.presentation.isShowing()) {
                bar.display.setSurface(surface);
                bar.presentation.show();
            }
            notifyReady(bar);
        } catch (JSONException e) {
            Log.w(TAG, "bad controlBarShow: " + json, e);
        }
    }

    private void onHideBar(String json) {
        try {
            String layer = new JSONObject(json).optString("layer", "");
            Bar bar = bars.get(layer);
            if (bar == null) return;
            bar.visible = false;
            bar.closing = false;
            VrTooltips.hide(this::sendCommand);
            if (bar.input != null) bar.input.cancel();
            hideLayer(layer);
            if (bar.presentation != null && bar.presentation.isShowing()) {
                bar.presentation.hide();
            }
            if (bar.display != null) {
                bar.display.setSurface(null);
            }
        } catch (JSONException e) {
            Log.w(TAG, "bad controlBarHide: " + json, e);
        }
    }

    private void createBar(Bar bar, Surface surface, int width) {
        bar.width = width;
        int density = env != null && env.density > 0 ? env.density : 160;
        DisplayManager dm = (DisplayManager) getSystemService(Context.DISPLAY_SERVICE);
        bar.display = dm.createVirtualDisplay("BettaBar-" + bar.layer, width, BAR_HEIGHT, density, null, 0);

        bar.presentation = new Presentation(this, bar.display.getDisplay()) {
            @Override
            protected void onCreate(Bundle savedInstanceState) {
                super.onCreate(savedInstanceState);
                if (getWindow() != null) {
                    getWindow().setFormat(PixelFormat.TRANSLUCENT);
                    getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                    getWindow().clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                    getWindow().getDecorView().setBackgroundColor(Color.TRANSPARENT);
                }

                setContentView(io.github.bubbagum88.questshell.R.layout.control_bar);
                bar.titleView = findViewById(io.github.bubbagum88.questshell.R.id.bar_title);
                bar.titleView.setMaxWidth(Math.round(bar.width * 0.45f));

                bar.backBtn = setupBarButton(findViewById(io.github.bubbagum88.questshell.R.id.bar_back),
                        VrButtons.Style.PILL, v -> sendAction(bar.layer, "custom", "back"));
                bar.pinBtn = setupBarButton(findViewById(io.github.bubbagum88.questshell.R.id.bar_pin),
                        VrButtons.Style.PILL, v -> sendAction(bar.layer, "system", "pin"));
                Button minimizeBtn = setupBarButton(findViewById(io.github.bubbagum88.questshell.R.id.bar_minimize),
                        VrButtons.Style.PILL, v -> sendAction(bar.layer, "system", "minimize"));
                Button closeBtn = setupBarButton(findViewById(io.github.bubbagum88.questshell.R.id.bar_close),
                        VrButtons.Style.DANGER, v -> sendAction(bar.layer, "system", "close"));

                VrTooltips.attach(bar.backBtn, () -> bar.closing ? null : "Back", null,
                        bar.layer, "bottom", ControlBarPanelService.this::sendCommand);
                VrTooltips.attach(bar.pinBtn, () -> bar.closing ? null : bar.pinBtn.getText().toString(), null,
                        bar.layer, "bottom", ControlBarPanelService.this::sendCommand);
                VrTooltips.attach(minimizeBtn, () -> bar.closing ? null : "Minimize", null,
                        bar.layer, "bottom", ControlBarPanelService.this::sendCommand);
                VrTooltips.attach(closeBtn, () -> bar.closing ? null : "Close", null,
                        bar.layer, "bottom", ControlBarPanelService.this::sendCommand);

                bar.input = new PanelInput(Objects.requireNonNull(getWindow()).getDecorView(), bar.width, BAR_HEIGHT, bar.layer);
            }
        };

        bar.display.setSurface(surface);
        bar.presentation.show();
    }

    private static Button setupBarButton(Button b, VrButtons.Style style, View.OnClickListener click) {
        VrButtons.apply(b, style);
        b.setOnClickListener(click);
        float d = b.getResources().getDisplayMetrics().density;
        int h = Math.round(28 * d);
        int padH = Math.round(12 * d);
        b.setMinHeight(h);
        b.setMinimumHeight(h);
        b.setPadding(padH, 0, padH, 0);
        b.setTextSize(12);
        return b;
    }

    private void updateBarState(Bar bar, JSONObject state) {
        if (bar.titleView == null || state == null) return;
        bar.titleView.setText(state.optString("displayName", ""));

        boolean backEnabled = false;
        JSONObject menu = state.optJSONObject("controlBarMenu");
        if (menu != null) {
            JSONObject items = menu.optJSONObject("controlBarMenuItems");
            if (items != null) {
                JSONObject back = items.optJSONObject("back");
                backEnabled = back != null && back.optBoolean("enabled", false);
            }
        }
        bar.backBtn.setVisibility(backEnabled ? View.VISIBLE : View.GONE);

        JSONObject pin = state.optJSONObject("pin");
        boolean pinEnabled = pin != null && pin.optBoolean("enabled", false);
        bar.pinBtn.setVisibility(pinEnabled ? View.VISIBLE : View.GONE);
        if (pinEnabled) {
            bar.pinBtn.setText(pin.optBoolean("pinned", false) ? "Unpin" : "Pin");
        }
    }

    private void notifyReady(Bar bar) {
        if (bar.presentation == null || bar.presentation.getWindow() == null) {
            showLayer(bar.layer);
            return;
        }
        View decor = bar.presentation.getWindow().getDecorView();
        decor.post(() -> {
            ViewTreeObserver vto = decor.getViewTreeObserver();
            if (vto == null || !vto.isAlive()) {
                showLayer(bar.layer);
                return;
            }
            vto.registerFrameCommitCallback(() -> showLayer(bar.layer));
            decor.invalidate();
        });
    }

    private void sendAction(String layer, String type, String action) {
        VrTooltips.hide(this::sendCommand);
        if ("minimize".equals(action) || "close".equals(action)) {
            Bar bar = bars.get(layer);
            if (bar != null) bar.closing = true;
        }
        try {
            String json = new JSONObject()
                    .put("layer", layer)
                    .put("type", type)
                    .put("action", action)
                    .put("autoClose", true)
                    .toString();
            sendCommand("controlBarAction " + json);
        } catch (JSONException e) {
            Log.e(TAG, "bad controlBarAction", e);
        }
    }

    private static Button barButton(Context ctx, String label, VrButtons.Style style, View.OnClickListener click) {
        Button b = VrButtons.make(ctx, label, style, click);
        float d = ctx.getResources().getDisplayMetrics().density;
        int h = Math.round(28 * d);
        int padH = Math.round(12 * d);
        b.setMinHeight(h);
        b.setMinimumHeight(h);
        b.setPadding(padH, 0, padH, 0);
        b.setTextSize(12);
        return b;
    }

    private static LinearLayout.LayoutParams gap(Context ctx, int rightDp) {
        float d = ctx.getResources().getDisplayMetrics().density;
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = Math.round(rightDp * d);
        return lp;
    }

    private void cleanupBars() {
        for (Bar bar : bars.values()) {
            if (bar.input != null) bar.input.cancel();
            if (bar.presentation != null) bar.presentation.dismiss();
            if (bar.display != null) {
                bar.display.setSurface(null);
                bar.display.release();
            }
        }
        bars.clear();
        surfaces.clear();
    }

    @Override
    public boolean onUnbind(Intent intent) {
        cleanupBars();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        cleanupBars();
        super.onDestroy();
    }
}
