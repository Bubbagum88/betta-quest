package io.github.bubbagum88.questshell.core;

import android.os.SystemClock;
import android.util.Log;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Turns VrShell's {@code inputFrame} commands into touches on a view
 * (spec 17: {@code inputFrame {"devices":[{"cursorX","cursorY",
 * "touchingState","directState","id"}...]}}).
 *
 * <p>Not yet seen with a pointer on the panel: the cursor's units are a
 * guess. Values within 0..1 are taken as a fraction of the panel, larger ones
 * as pixels. A device that starts touching gets the pointer until it lets go.
 * Logs (Betta/PanelInput) the first 40 frames with a non-zero cursor or a
 * touch, and every touch down and up, to settle the units on the headset.
 */
public final class PanelInput {
    private static final String TAG = "Betta/PanelInput";
    private static final int LOG_FIRST = 40;

    private final View target;
    private final int width;
    private final int height;
    private int activeId = -1;
    private long downTime;
    private float lastX, lastY;
    private int logged;

    public PanelInput(View target, int width, int height) {
        this.target = target;
        this.width = width;
        this.height = height;
    }

    /** Handles one command; ignores everything but inputFrame. Main thread. */
    public void onCommand(String command) {
        if (!command.startsWith("inputFrame ")) return;
        JSONArray devices;
        try {
            devices = new JSONObject(command.substring("inputFrame ".length())).getJSONArray("devices");
        } catch (JSONException e) {
            if (logged++ < LOG_FIRST) Log.w(TAG, "bad inputFrame: " + command);
            return;
        }
        for (int i = 0; i < devices.length(); i++) {
            JSONObject d = devices.optJSONObject(i);
            if (d == null) continue;
            int id = d.optInt("id", -1);
            double cx = d.optDouble("cursorX", 0);
            double cy = d.optDouble("cursorY", 0);
            boolean touching = d.optBoolean("touchingState", false);
            if ((cx != 0 || cy != 0 || touching) && logged < LOG_FIRST) {
                logged++;
                Log.i(TAG, "device " + id + " cursor " + cx + "," + cy + " touching " + touching
                        + " direct " + d.optBoolean("directState", false));
            }
            float x = toPixels(cx, width);
            float y = toPixels(cy, height);
            if (activeId == -1 && touching) {
                activeId = id;
                downTime = SystemClock.uptimeMillis();
                send(MotionEvent.ACTION_DOWN, x, y);
                Log.i(TAG, "down (device " + id + ") at " + x + "," + y);
            } else if (id == activeId && touching) {
                if (x != lastX || y != lastY) send(MotionEvent.ACTION_MOVE, x, y);
            } else if (id == activeId) {
                send(MotionEvent.ACTION_UP, lastX, lastY);
                Log.i(TAG, "up (device " + id + ") at " + lastX + "," + lastY);
                activeId = -1;
            }
        }
    }

    /** Lets go of a pointer that is still down (the panel went away). */
    public void cancel() {
        if (activeId != -1) {
            send(MotionEvent.ACTION_CANCEL, lastX, lastY);
            activeId = -1;
        }
    }

    static float toPixels(double value, int size) {
        return (float) (value >= 0 && value <= 1 ? value * size : value);
    }

    private void send(int action, float x, float y) {
        lastX = x;
        lastY = y;
        MotionEvent event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, y, 0);
        event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        target.dispatchTouchEvent(event);
        event.recycle();
    }
}
