package io.github.bubbagum88.questshell.core;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Sends VrShell hover tooltips (tooltip show / tooltip hide) from any view. */
public final class VrTooltips {
    private static final String TAG = "Betta/VrTooltips";

    private static final long DELAY_MS = 300;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static long nextCookie = 1;
    private static long activeCookie = 0;
    private static Runnable pendingRunnable;

    private VrTooltips() {}

    private static final class TooltipState {
        long cookie;
        Runnable pending;
    }

    public static void attach(View view, String text, String hostLayer, String position,
                              Consumer<String> sendCommand) {
        attach(view, () -> text, null, hostLayer, position, DELAY_MS, sendCommand);
    }

    /** As above with the hover delay given: stock shows the Library tile's tooltip at once (spec 60 section 4). */
    public static void attach(View view, String text, String hostLayer, String position,
                              long delayMs, Consumer<String> sendCommand) {
        attach(view, () -> text, null, hostLayer, position, delayMs, sendCommand);
    }

    public static void attach(View view, Supplier<String> text, Supplier<String> subtext,
                              String hostLayer, String position, Consumer<String> sendCommand) {
        attach(view, text, subtext, hostLayer, position, DELAY_MS, sendCommand);
    }

    public static void attach(View view, Supplier<String> text, Supplier<String> subtext,
                              String hostLayer, String position, long delayMs,
                              Consumer<String> sendCommand) {
        // One state per view: a shared field made every view's hover and
        // detach act on the cookie of whichever view was attached last.
        final TooltipState state = new TooltipState();

        Runnable cancelMine = () -> {
            if (state.pending != null) {
                MAIN.removeCallbacks(state.pending);
                if (pendingRunnable == state.pending) pendingRunnable = null;
                state.pending = null;
            }
        };

        Runnable hideIfOwner = () -> {
            cancelMine.run();
            if (state.cookie != 0 && activeCookie == state.cookie) {
                activeCookie = 0;
                sendCommand.accept("tooltip hide");
            }
        };

        view.setOnHoverListener((v, ev) -> {
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_HOVER_ENTER) {
                hide(sendCommand);
                if (text.get() == null) return false;
                if (pendingRunnable != null) {
                    MAIN.removeCallbacks(pendingRunnable);
                    pendingRunnable = null;
                }
                if (text.get() == null) return false; // Suppressed (e.g. during close/minimize animation)
                long cookie = nextCookie++;
                state.cookie = cookie;
                state.pending = () -> {
                    if (pendingRunnable == state.pending) pendingRunnable = null;
                    state.pending = null;
                    if (!v.isAttachedToWindow() || !v.isHovered()) return;
                    String title = text.get();
                    if (title == null || title.isEmpty()) return;
                    String sub = subtext != null ? subtext.get() : null;
                    String json = buildJson(v, cookie, title, sub, hostLayer, position);
                    if (json != null) {
                        activeCookie = cookie;
                        sendCommand.accept("tooltip show " + json);
                    }
                };
                pendingRunnable = state.pending;
                MAIN.postDelayed(state.pending, delayMs);
            } else if (action == MotionEvent.ACTION_HOVER_EXIT) {
                hideIfOwner.run();
            }
            return false;
        });

        view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {}
            @Override public void onViewDetachedFromWindow(View v) { hideIfOwner.run(); }
        });
    }

    public static void hide(Consumer<String> sendCommand) {
        if (pendingRunnable != null) {
            MAIN.removeCallbacks(pendingRunnable);
            pendingRunnable = null;
        }
        if (activeCookie != 0) {
            activeCookie = 0;
            if (sendCommand != null) sendCommand.accept("tooltip hide");
        }
    }

    private static String buildJson(View view, long cookie, String text, String subtext,
                                    String hostLayer, String position) {
        View root = view.getRootView();
        int rw = root.getWidth();
        int rh = root.getHeight();
        if (rw <= 0 || rh <= 0) return null;

        int[] loc = new int[2];
        view.getLocationInWindow(loc);
        float x = loc[0];
        float y = loc[1];
        float w = view.getWidth();
        float h = view.getHeight();

        float px, py;
        switch (position) {
            case "bottom":
                px = x + w / 2f;
                py = y + h;
                break;
            case "left":
                px = x;
                py = y + h / 2f;
                break;
            case "right":
                px = x + w;
                py = y + h / 2f;
                break;
            case "top":
            default:
                px = x + w / 2f;
                py = y;
                break;
        }

        double u = px / rw;
        double v = 1.0 - (py / rh);
        try {
            JSONObject obj = new JSONObject()
                    .put("tooltipId", "betta_" + cookie)
                    .put("text", text)
                    .put("position", position)
                    .put("hostLayerName", hostLayer)
                    .put("hostLayerUCoordinate", u)
                    .put("hostLayerVCoordinate", v);
            if (subtext != null && !subtext.isEmpty()) obj.put("subtext", subtext);
            return obj.toString();
        } catch (JSONException e) {
            Log.e(TAG, "bad JSON: " + e);
            return null;
        }
    }
}
