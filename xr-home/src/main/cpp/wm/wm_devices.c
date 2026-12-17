/* See wm_devices.h. */
#include "wm_devices.h"

#include <math.h>
#include <string.h>

void wm_devices_init(WmDevices *d) {
    memset(d, 0, sizeof *d);
    d->primary = WM_DEVICE_NONE;
    d->secondary = WM_DEVICE_NONE;
    d->previousPrimary = WM_DEVICE_NONE;
}

static int find(const WmDevices *d, int id) {
    for (int i = 0; i < d->count; i++)
        if (d->dev[i].id == id) return i;
    return -1;
}

bool wm_devices_add(WmDevices *d, int id, WmDeviceKind kind) {
    if (id < 0 || d->count >= WM_MAX_DEVICES || find(d, id) >= 0) return false;
    d->dev[d->count].id = id;
    d->dev[d->count].kind = kind;
    d->count++;
    return true;
}

void wm_devices_remove(WmDevices *d, int id) {
    int i = find(d, id);
    if (i < 0) return;
    memmove(&d->dev[i], &d->dev[i + 1], (size_t)(d->count - i - 1) * sizeof d->dev[0]);
    d->count--;
    if (d->primary == id) {
        d->primary = WM_DEVICE_NONE;
        d->secondary = WM_DEVICE_NONE;
    }
    if (d->secondary == id) d->secondary = WM_DEVICE_NONE;
}

bool wm_devices_set_primary(WmDevices *d, int primary, int secondary) {
    bool changed = false;
    if (primary >= 0 && find(d, primary) >= 0) {
        if (d->primary != primary) {
            d->previousPrimary = d->primary;
            d->primary = primary;
            d->switches++;
            changed = true;
        }
    } else {
        changed = d->primary != WM_DEVICE_NONE;
        d->primary = WM_DEVICE_NONE;
    }

    d->secondary = WM_DEVICE_NONE;
    if (secondary == WM_DEVICE_AUTO) {
        if (d->primary != WM_DEVICE_NONE)
            for (int i = 0; i < d->count; i++)
                if (d->dev[i].id != d->primary) {
                    d->secondary = d->dev[i].id;
                    break;
                }
    } else if (secondary >= 0 && find(d, secondary) >= 0) {
        d->secondary = secondary;
    }
    return changed;
}

bool wm_route_use_secondary(bool primarySelect, bool primaryAltSelect,
                            bool secondarySelect, bool secondaryAltSelect) {
    return !(primarySelect || primaryAltSelect) && (secondarySelect || secondaryAltSelect);
}

float wm_keyboard_hand_distance(WmPose keyboard, WmVec3 boxMin, WmVec3 boxMax,
                                WmVec3 handPoint) {
    WmVec3 p = wm_to_local(&keyboard, handPoint);
    p.z -= 0.025f;
    float cx = (boxMin.x + boxMax.x) * 0.5f, hx = (boxMax.x - boxMin.x) * 0.5f;
    float cy = (boxMin.y + boxMax.y) * 0.5f, hy = (boxMax.y - boxMin.y) * 0.5f + 0.01f;
    float cz = (boxMin.z + boxMax.z) * 0.5f, hz = (boxMax.z - boxMin.z) * 0.5f;
    float ex = fabsf(p.x - cx) - hx;
    float ey = fabsf(p.y - cy) - hy;
    float ez = fabsf(p.z - cz) - hz;
    if (ex < 0.0f && ey < 0.0f && ez < 0.0f) return 0.0f;
    float m = ex > ey ? ex : ey;
    return m > ez ? m : ez;
}

WmHandFade wm_hand_fade(float distance) {
    WmHandFade f;
    if (distance < 0.025f) {
        f.handAlpha = 0.0f;
        f.passthroughAlpha = 1.0f;
    } else if (distance < 0.06f) {
        float t = (0.06f - distance) / 0.035f;
        f.passthroughAlpha = t;
        f.handAlpha = 1.0f - t;
    } else {
        f.handAlpha = 1.0f;
        f.passthroughAlpha = 0.0f;
    }
    return f;
}

static bool button_ok(int b) { return b >= 0 && b < 32; }

WmMapError wm_button_map_check(const WmButtonOverride *ov, int nOv,
                               const WmButtonCombo *co, int nCo) {
    unsigned froms = 0, tos = 0, comboSources = 0;
    for (int i = 0; i < nOv; i++) {
        if (!button_ok(ov[i].from) || !button_ok(ov[i].to)) return WM_MAP_BAD_BUTTON;
        unsigned f = 1u << ov[i].from;
        if (froms & f) return WM_MAP_OVERRIDE_DUPLICATE;
        froms |= f;
        tos |= 1u << ov[i].to;
    }
    if (froms & tos) return WM_MAP_OVERRIDE_TO_OVERRIDDEN;
    for (int i = 0; i < nCo; i++) comboSources |= co[i].sources;
    if (tos & comboSources) return WM_MAP_OVERRIDE_TO_COMBO_SOURCE;
    for (int i = 0; i < nCo; i++) {
        unsigned s = co[i].sources;
        if (!button_ok(co[i].to)) return WM_MAP_BAD_BUTTON;
        if (s == 0 || (s & (s - 1)) == 0) return WM_MAP_COMBO_TOO_FEW;
        for (int j = 0; j < i; j++)
            if (co[j].sources == s) return WM_MAP_COMBO_DUPLICATE;
        if (froms & (1u << co[i].to)) return WM_MAP_COMBO_TO_OVERRIDDEN;
    }
    return WM_MAP_OK;
}

long long wm_haptic_envelope(const unsigned char *samples, int n, float *amplitudes) {
    if (n <= 0) return 0;
    for (int i = 0; i < n; i++) amplitudes[i] = (float)samples[i] / 255.0f;
    return (long long)n * 2000000LL;
}

bool wm_android_device_active(double lastChange, double now) {
    return now - lastChange <= WM_ANDROID_ACTIVE_SECONDS;
}

bool wm_android_key_held(bool down, double downTime, double now) {
    return down || (now - downTime >= 0.0 && now - downTime <= WM_ANDROID_KEY_HOLD_SECONDS);
}
