package io.github.bubbagum88.questshell.core;

import android.annotation.SuppressLint;
import android.os.SystemClock;
import android.util.Log;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.Display;
import android.view.WindowManager;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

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
    private static final long ACTION_BUTTONS = PanelButton.buttonsToValue(EnumSet.of(PanelButton.A, PanelButton.X, PanelButton.RIGHT_TRIGGER, PanelButton.TOUCH, PanelButton.JOYSTICK_PRESS, PanelButton.REMOTE_TRIGGER));

    public static final String MAIN_LAYER = "#main";

    private final View target;
    private int width;
    private int height;
    private final String layer;
    private int activeId = -1;
    private boolean isDown;
    private long downTime;
    private float lastX, lastY;
    private int logged;
    private final List<View> windowViews;
    private final Object windowLock;
    private View touchTarget;
    private boolean isHovering;
    private boolean blockDownUntilRelease;
    private View hoverTarget;

    public PanelInput(View target, int width, int height) {
        this(target, width, height, MAIN_LAYER);
    }

    @SuppressWarnings("unchecked")
    public PanelInput(View target, int width, int height, String layer) {
        this.target = target;
        this.width = width;
        this.height = height;
        this.layer = layer;
        List<View> views = null;
        Object lock = null;
        try {
            @SuppressLint("PrivateApi") Class<?> wmg = Class.forName("android.view.WindowManagerGlobal");
            Object instance = wmg.getMethod("getInstance").invoke(null);
            @SuppressLint("DiscouragedPrivateApi") Field viewsField = wmg.getDeclaredField("mViews");
            viewsField.setAccessible(true);
            @SuppressLint("DiscouragedPrivateApi") Field lockField = wmg.getDeclaredField("mLock");
            lockField.setAccessible(true);
            views = (List<View>) viewsField.get(instance);
            lock = lockField.get(instance);
        } catch (ReflectiveOperationException e) {
            Log.e(TAG, "WindowManagerGlobal unavailable; popups/dialogs won't receive touches", e);
        }
        this.windowViews = views;
        this.windowLock = lock;
    }

    public void setSize(int width, int height) {
        this.width = width;
        this.height = height;
    }

    /**
     * Handles one command; ignores everything but inputFrame. Main thread.
     */
    public void onCommand(String command) {
        String[] splitCommand = command.split(" ");
        String commandType = splitCommand[0];
        if ("layeredInput".equals(commandType)) {
            if (splitCommand.length < 6) {
                if (logged++ < LOG_FIRST) Log.w(TAG, "bad layeredInput: " + command);
                return;
            }
            if (!layer.equals(splitCommand[1])) {
                // The pointer is on another layer: end this layer's touch, and
                // if the button is still held, don't start a new one when it
                // comes back until it's released (as when it leaves the layer).
                boolean held = isDown;
                if (isHovering || isDown || activeId != -1) cancel();
                if (held) blockDownUntilRelease = true;
                return;
            }
            try {
                float x = (float) (Double.parseDouble(splitCommand[2]) * width);
                float y = (float) ((1.0 - Double.parseDouble(splitCommand[3])) * height);
                long buttons = Long.parseLong(splitCommand[4]);
                long flags = Long.parseLong(splitCommand[5]);

                boolean pointerValid = (flags & 1L) != 0;
                boolean inside = pointerValid && x >= 0 && x <= width && y >= 0 && y <= height;
                boolean pressed = (buttons & ACTION_BUTTONS) != 0;

                if (pressed && isDown) {
                    if (!inside) {
                        isDown = false;
                        blockDownUntilRelease = true;
                        send(MotionEvent.ACTION_CANCEL, lastX, lastY);
                        if (isHovering) {
                            isHovering = false;
                            sendHover(MotionEvent.ACTION_HOVER_EXIT, lastX, lastY);
                        }
                    } else if (x != lastX || y != lastY) {
                        send(MotionEvent.ACTION_MOVE, x, y);
                    }
                } else if (pressed && inside && !blockDownUntilRelease) {
                    isDown = true;
                    downTime = SystemClock.uptimeMillis();
                    send(MotionEvent.ACTION_DOWN, x, y);
                } else if (!pressed) {
                    blockDownUntilRelease = false;
                    if (isDown) {
                        isDown = false;
                        if (inside) {
                            if (x != lastX || y != lastY) send(MotionEvent.ACTION_MOVE, x, y);
                            send(MotionEvent.ACTION_UP, x, y);
                        } else {
                            send(MotionEvent.ACTION_CANCEL, lastX, lastY);
                        }
                    }
                    if (inside) {
                        isHovering = true;
                        sendHover(MotionEvent.ACTION_HOVER_MOVE, x, y);
                    } else if (isHovering) {
                        isHovering = false;
                        sendHover(MotionEvent.ACTION_HOVER_EXIT, lastX, lastY);
                    }
                }
            } catch (NumberFormatException e) {
                if (logged++ < LOG_FIRST) Log.w(TAG, "bad layeredInput: " + command);
            }
        } else if ("inputFrame".equals(commandType)) {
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
        } else if ("focusStateChanged".equals(commandType)) {
            try {
                boolean focused = new JSONObject(command.substring("focusStateChanged ".length()))
                        .optBoolean("inputFocus", true);
                if (!focused) cancel();
            } catch (JSONException e) {
                Log.w(TAG, "bad focusStateChanged: " + command, e);
            }
        }
    }

    /**
     * Lets go of a pointer that is still down (the panel went away).
     */
    public void cancel() {
        blockDownUntilRelease = false;
        if (isHovering) {
            isHovering = false;
            sendHover(MotionEvent.ACTION_HOVER_EXIT, lastX, lastY);
        }
        if (activeId != -1 || isDown) {
            send(MotionEvent.ACTION_CANCEL, lastX, lastY);
            isDown = false;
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
        dispatchToDisplayWindows(event, x, y);
        event.recycle();
    }

    private void dispatchToDisplayWindows(MotionEvent event, float x, float y) {
        Display display = target != null ? target.getDisplay() : null;
        if (display == null || windowViews == null || windowLock == null) {
            if (target != null) target.dispatchTouchEvent(event);
            return;
        }

        int action = event.getActionMasked();
        if (action != MotionEvent.ACTION_DOWN) {
            View active = touchTarget;
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                touchTarget = null;
            }
            if (active != null && active.isAttachedToWindow()) {
                dispatchWithOffset(active, event);
            } else {
                target.dispatchTouchEvent(event);
            }
            return;
        }

        int displayId = display.getDisplayId();
        List<View> onDisplay = new ArrayList<>();
        synchronized (windowLock) {
            for (View v : windowViews) {
                if (v.getVisibility() == View.VISIBLE
                        && v.getDisplay() != null
                        && v.getDisplay().getDisplayId() == displayId) {
                    onDisplay.add(v);
                }
            }
        }

        int[] loc = new int[2];
        for (int i = onDisplay.size() - 1; i >= 0; i--) {
            View v = onDisplay.get(i);
            v.getLocationOnScreen(loc);
            float lx = x - loc[0];
            float ly = y - loc[1];
            boolean inside = lx >= 0 && lx < v.getWidth() && ly >= 0 && ly < v.getHeight();
            if (inside) {
                touchTarget = v;
                dispatchWithOffset(v, event);
                return;
            }
            if (v.getLayoutParams() instanceof WindowManager.LayoutParams) {
                int flags = ((WindowManager.LayoutParams) v.getLayoutParams()).flags;
                if ((flags & WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH) != 0) {
                    event.setAction(MotionEvent.ACTION_OUTSIDE);
                    dispatchWithOffset(v, event);
                    event.setAction(MotionEvent.ACTION_DOWN);
                }
                if ((flags & WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) == 0) {
                    return; // modal dialog/popup consumes outside touches
                }
            }
        }
        target.dispatchTouchEvent(event);
    }

    private static void dispatchWithOffset(View v, MotionEvent event) {
        int[] loc = new int[2];
        v.getLocationOnScreen(loc);
        event.offsetLocation(-loc[0], -loc[1]);
        v.dispatchTouchEvent(event);
        event.offsetLocation(loc[0], loc[1]);
    }

    private void sendHover(int action, float x, float y) {
        lastX = x;
        lastY = y;
        long now = SystemClock.uptimeMillis();
        MotionEvent event = MotionEvent.obtain(now, now, action, x, y, 0);
        event.setSource(InputDevice.SOURCE_MOUSE);
        dispatchHoverToDisplayWindows(event, x, y);
        event.recycle();
    }

    private void dispatchHoverToDisplayWindows(MotionEvent event, float x, float y) {
        Display display = target != null ? target.getDisplay() : null;
        if (display == null || windowViews == null || windowLock == null) {
            if (target != null) target.dispatchGenericMotionEvent(event);
            return;
        }

        if (event.getActionMasked() == MotionEvent.ACTION_HOVER_EXIT) {
            if (hoverTarget != null && hoverTarget.isAttachedToWindow()) {
                dispatchGenericWithOffset(hoverTarget, event);
            } else {
                target.dispatchGenericMotionEvent(event);
            }
            hoverTarget = null;
            return;
        }

        View hit = findDisplayWindowAt(display.getDisplayId(), x, y);
        if (hoverTarget != null && hoverTarget != hit && hoverTarget.isAttachedToWindow()) {
            MotionEvent exit = MotionEvent.obtain(event);
            exit.setAction(MotionEvent.ACTION_HOVER_EXIT);
            dispatchGenericWithOffset(hoverTarget, exit);
            exit.recycle();
        }
        hoverTarget = hit;
        if (hit != null) {
            dispatchGenericWithOffset(hit, event);
        }
    }

    private View findDisplayWindowAt(int displayId, float x, float y) {
        List<View> onDisplay = new ArrayList<>();
        synchronized (windowLock) {
            for (View v : windowViews) {
                if (v.getVisibility() == View.VISIBLE
                        && v.getDisplay() != null
                        && v.getDisplay().getDisplayId() == displayId) {
                    onDisplay.add(v);
                }
            }
        }
        int[] loc = new int[2];
        for (int i = onDisplay.size() - 1; i >= 0; i--) {
            View v = onDisplay.get(i);
            v.getLocationOnScreen(loc);
            float lx = x - loc[0];
            float ly = y - loc[1];
            if (lx >= 0 && lx < v.getWidth() && ly >= 0 && ly < v.getHeight()) {
                return v;
            }
            if (v.getLayoutParams() instanceof WindowManager.LayoutParams) {
                int flags = ((WindowManager.LayoutParams) v.getLayoutParams()).flags;
                if ((flags & WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) == 0) {
                    return null;
                }
            }
        }
        return target;
    }

    private static void dispatchGenericWithOffset(View v, MotionEvent event) {
        int[] loc = new int[2];
        v.getLocationOnScreen(loc);
        event.offsetLocation(-loc[0], -loc[1]);
        v.dispatchGenericMotionEvent(event);
        event.offsetLocation(loc[0], loc[1]);
    }
}
