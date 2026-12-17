/*
 * Betta window manager: input devices (controllers and hands), which one
 * is the primary pointer, and fading rendered hands near a tracked
 * keyboard.
 *
 * Behaviour matches VrShell's native input manager, legacy input router
 * and hand fade logic (libshell.so; notes per function in
 * docs/vrshell-native-port/CHECKLIST.md). Betta's own code and names.
 * Pure C on top of wm_geom.h, tested on a PC (xr-home/test/wm_test.c).
 */
#ifndef BETTA_WM_DEVICES_H
#define BETTA_WM_DEVICES_H

#include "wm_geom.h"

#ifdef __cplusplus
extern "C" {
#endif

#define WM_MAX_DEVICES 8
#define WM_DEVICE_NONE (-1)
/* Pass as the secondary id to let the table pick it (VrShell's rule: the
 * first other device). */
#define WM_DEVICE_AUTO (-2)

typedef enum { WM_DEV_CONTROLLER = 0, WM_DEV_HAND = 1 } WmDeviceKind;

typedef struct {
    int id;
    WmDeviceKind kind;
} WmDevice;

typedef struct {
    WmDevice dev[WM_MAX_DEVICES]; /* in the order they were added */
    int count;
    int primary;    /* device id or WM_DEVICE_NONE */
    int secondary;  /* device id or WM_DEVICE_NONE */
    int previousPrimary;
    int switches;   /* times the primary changed (for logs) */
} WmDevices;

void wm_devices_init(WmDevices *d);
/* False when the table is full or the id is already there. */
bool wm_devices_add(WmDevices *d, int id, WmDeviceKind kind);
/* Removing the primary clears both primary and secondary, as VrShell
 * does; removing the secondary clears only it. */
void wm_devices_remove(WmDevices *d, int id);
/* Sets the primary device. An id not in the table clears the primary.
 * secondary: a device id, WM_DEVICE_AUTO (first device that isn't the
 * primary) or WM_DEVICE_NONE. An unknown secondary id clears it.
 * Returns true when the primary changed. */
bool wm_devices_set_primary(WmDevices *d, int primary, int secondary);

/* Which of the two devices drives the single legacy pointer this frame.
 * VrShell keeps the primary unless the primary has no select held (either
 * select button) and the secondary does; then the secondary drives it. */
bool wm_route_use_secondary(bool primarySelect, bool primaryAltSelect,
                            bool secondarySelect, bool secondaryAltSelect);

/* ---- button remapping rules ---- */

/* A remap for one device: an override turns one button into another; a
 * combination turns a set of buttons held together into one button.
 * Buttons are numbered 0..31 (combination sources are a bit mask). */
typedef struct { int from, to; } WmButtonOverride;
typedef struct { unsigned sources; int to; } WmButtonCombo;

typedef enum {
    WM_MAP_OK = 0,
    WM_MAP_OVERRIDE_DUPLICATE,      /* two overrides of the same button */
    WM_MAP_OVERRIDE_TO_OVERRIDDEN,  /* an override's result is itself overridden */
    WM_MAP_OVERRIDE_TO_COMBO_SOURCE,/* an override's result feeds a combination */
    WM_MAP_COMBO_TOO_FEW,           /* fewer than two source buttons */
    WM_MAP_COMBO_DUPLICATE,         /* two combinations with the same sources */
    WM_MAP_COMBO_TO_OVERRIDDEN,     /* a combination's result is overridden */
    WM_MAP_BAD_BUTTON,              /* a number outside 0..31 */
} WmMapError;

/* Checks a remap against VrShell's input config rules, in its order:
 * overrides first, then combinations. */
WmMapError wm_button_map_check(const WmButtonOverride *ov, int nOv,
                               const WmButtonCombo *co, int nCo);

/* ---- haptics ---- */

/* VrShell plays haptic clips as amplitude envelopes (OpenXR
 * XR_FB_haptic_amplitude_envelope): one byte per sample, 0..255 ->
 * 0..1, each sample 2 ms long. Writes n amplitudes and returns the
 * clip's duration in nanoseconds (0 for an empty clip, which VrShell
 * treats as a caller error). */
long long wm_haptic_envelope(const unsigned char *samples, int n, float *amplitudes);

/* ---- hands near a tracked keyboard ---- */

/* Distance (metres) from a hand point to a keyboard's box, VrShell's
 * measure: the point is taken into the keyboard's space and moved 2.5 cm
 * along -Z, the box is padded 1 cm in Y; 0 when inside, else the largest
 * per-axis distance outside the box. */
float wm_keyboard_hand_distance(WmPose keyboard, WmVec3 boxMin, WmVec3 boxMax,
                                WmVec3 handPoint);

/* Hand fade by that distance: under 2.5 cm the rendered hand is hidden
 * and the passthrough hand fully shown; from 2.5 to 6 cm they cross-fade
 * linearly; beyond 6 cm the rendered hand is fully shown and passthrough
 * off. */
typedef struct {
    float handAlpha;        /* rendered (virtual) hand */
    float passthroughAlpha; /* passthrough hand cut-out; 0 = off */
} WmHandFade;

WmHandFade wm_hand_fade(float distance);

#ifdef __cplusplus
}
#endif
/* ---- Android input devices -------------------------------------------- */

#define WM_ANDROID_ACTIVE_SECONDS 30.0
#define WM_ANDROID_KEY_HOLD_SECONDS 0.4

/* An Android mouse or keyboard counts as the active input device for 30 s
 * after its last state change. */
bool wm_android_device_active(double lastChange, double now);

/* An Android key press is reported as held while the key is still down, or
 * for 0.4 s after its down event (so a quick tap still registers). */
bool wm_android_key_held(bool down, double downTime, double now);

#endif
