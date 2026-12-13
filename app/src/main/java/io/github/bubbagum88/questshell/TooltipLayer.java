package io.github.bubbagum88.questshell;

import android.app.Presentation;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.Surface;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONException;
import org.json.JSONObject;

import io.github.bubbagum88.questshell.core.PanelEnvironment;

/** Renders VrShell's shared "tooltip" layer onto panelSurface:tooltip. */
public final class TooltipLayer {
    private static final String TAG = "Betta/Tooltip";
    private static final String LAYER = "tooltip";

    private final Context serviceContext;
    private final PanelService panel;
    private Surface surface;
    private int density = 160;
    private VirtualDisplay display;
    private Presentation presentation;
    private int curW, curH;
    private int showGen;

    public TooltipLayer(Context serviceContext, PanelService panel) {
        this.serviceContext = serviceContext;
        this.panel = panel;
    }

    public void setSurface(Surface surface, PanelEnvironment env) {
        this.surface = surface;
        if (env != null && env.density > 0) this.density = env.density;
    }

    public boolean onCommand(String command) {
        if (command == null) return false;
        if (command.startsWith("tooltipShow ")) {
            show(command.substring("tooltipShow ".length()));
            return true;
        }
        if ("tooltipHide".equals(command) || command.startsWith("tooltipHide ")) {
            hide();
            return true;
        }
        return false;
    }

    void show(String json) {
        if (surface == null) return;
        String text, subtext, position;
        try {
            JSONObject obj = new JSONObject(json);
            text = obj.optString("text", "").trim();
            subtext = obj.optString("subtext", "").trim();
            position = obj.optString("position", "top");
        } catch (JSONException e) {
            Log.w(TAG, "bad tooltipShow: " + json, e);
            return;
        }
        if (text.isEmpty()) {
            hide();
            return;
        }

        View content = buildView(serviceContext, text, subtext, position);
        float d = serviceContext.getResources().getDisplayMetrics().density;
        int maxW = Math.round(288 * d);
        int maxH = Math.round(160 * d);
        content.measure(
                View.MeasureSpec.makeMeasureSpec(maxW, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(maxH, View.MeasureSpec.AT_MOST));
        int w = Math.max(1, content.getMeasuredWidth());
        int h = Math.max(1, content.getMeasuredHeight());

        if (display == null || w != curW || h != curH) {
            releaseDisplay();
            curW = w;
            curH = h;
            DisplayManager dm = (DisplayManager) serviceContext.getSystemService(Context.DISPLAY_SERVICE);
            display = dm.createVirtualDisplay("BettaTooltip", w, h, density, null, 0);
            presentation = new Presentation(serviceContext, display.getDisplay()) {
                @Override
                protected void onCreate(Bundle savedInstanceState) {
                    super.onCreate(savedInstanceState);
                    if (getWindow() != null) {
                        getWindow().setFormat(PixelFormat.TRANSLUCENT);
                        getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                        getWindow().getDecorView().setBackgroundColor(Color.TRANSPARENT);
                    }
                    setContentView(content);
                }
            };
        } else if (presentation != null) {
            presentation.setContentView(content);
        }

        panel.sendCommand(
                "layerVisibility " + LAYER + " 0",
                "layerResize " + LAYER + " " + w + " " + h + " 1 0",
                "layerHittestable " + LAYER + " 0",
                "layerScaleDensity " + LAYER + " 1.000000");

        display.setSurface(surface);
        if (!presentation.isShowing()) presentation.show();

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

    public void hide() {
        showGen++;
        panel.hideLayer(LAYER);
        if (presentation != null && presentation.isShowing()) {
            presentation.hide();
        }
        if (display != null) {
            display.setSurface(null);
        }
    }

    public void destroy() {
        showGen++;
        releaseDisplay();
        surface = null;
    }

    private void releaseDisplay() {
        if (presentation != null) {
            presentation.dismiss();
            presentation = null;
        }
        if (display != null) {
            display.setSurface(null);
            display.release();
            display = null;
        }
        curW = 0;
        curH = 0;
    }

    private static View buildView(Context ctx, String text, String subtext, String position) {
        float d = ctx.getResources().getDisplayMetrics().density;
        int bgColor = ctx.getColor(io.github.bubbagum88.questshell.core.R.color.vr_dock_bg);

        LinearLayout container = new LinearLayout(ctx);
        container.setGravity(Gravity.CENTER);
        boolean horizontal = "left".equals(position) || "right".equals(position);
        container.setOrientation(horizontal ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);

        LinearLayout bubble = new LinearLayout(ctx);
        bubble.setOrientation(LinearLayout.VERTICAL);
        int padH = Math.round(12 * d);
        int padV = Math.round(7 * d);
        bubble.setPadding(padH, padV, padH, padV);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(10 * d);
        bubble.setBackground(bg);

        TextView titleView = new TextView(ctx);
        titleView.setText(text);
        titleView.setTextSize(13);
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        titleView.setTextColor(ctx.getColor(io.github.bubbagum88.questshell.core.R.color.vr_text_primary));
        bubble.addView(titleView);

        if (!subtext.isEmpty()) {
            TextView subView = new TextView(ctx);
            subView.setText(subtext);
            subView.setTextSize(11);
            subView.setTextColor(ctx.getColor(io.github.bubbagum88.questshell.core.R.color.vr_text_secondary));
            bubble.addView(subView);
        }

        View caret = new CaretView(ctx, bgColor, position, d);
        boolean caretBefore = "bottom".equals(position) || "right".equals(position);
        if (caretBefore) container.addView(caret);
        container.addView(bubble, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (!caretBefore) container.addView(caret);

        return container;
    }

    private static final class CaretView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final String position;

        CaretView(Context ctx, int color, String position, float d) {
            super(ctx);
            this.position = position;
            paint.setColor(color);
            paint.setStyle(Paint.Style.FILL);
            boolean horiz = "left".equals(position) || "right".equals(position);
            int w = Math.round((horiz ? 6 : 10) * d);
            int h = Math.round((horiz ? 10 : 6) * d);
            setLayoutParams(new LinearLayout.LayoutParams(w, h));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            path.reset();
            if ("bottom".equals(position)) { // sits on top pointing up
                path.moveTo(w / 2f, 0);
                path.lineTo(w, h);
                path.lineTo(0, h);
            } else if ("left".equals(position)) { // sits on right pointing right
                path.moveTo(w, h / 2f);
                path.lineTo(0, h);
                path.lineTo(0, 0);
            } else if ("right".equals(position)) { // sits on left pointing left
                path.moveTo(0, h / 2f);
                path.lineTo(w, 0);
                path.lineTo(w, h);
            } else { // "top": sits on bottom pointing down
                path.moveTo(0, 0);
                path.lineTo(w, 0);
                path.lineTo(w / 2f, h);
            }
            path.close();
            canvas.drawPath(path, paint);
        }
    }
}
