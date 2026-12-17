/* Betta window manager layers. See wm_layers.h. */
#include "wm_layers.h"

#include <string.h>

void wm_layers_clear(WmLayerList *l) { memset(l->count, 0, sizeof l->count); }

bool wm_layers_add(WmLayerList *l, WmSlot slot, int id) {
    if ((int)slot < 0 || slot >= WM_SLOT_COUNT || l->count[slot] >= WM_MAX_FRAME_LAYERS) return false;
    l->layer[slot][l->count[slot]++] = id;
    return true;
}

int wm_layers_order(const WmLayerList *l, int *out, int max) {
    int n = 0;
    for (int s = 0; s < WM_SLOT_COUNT; s++)
        for (int i = 0; i < l->count[s] && n < max; i++) out[n++] = l->layer[s][i];
    return n;
}

bool wm_frame_begin(WmFrameState *s) {
    if (*s == WM_FRAME_BEGAN) return false;
    *s = WM_FRAME_BEGAN;
    return true;
}

bool wm_frame_end(WmFrameState *s) {
    if (*s != WM_FRAME_BEGAN) return false;
    *s = WM_FRAME_ENDED;
    return true;
}

void wm_retire_poll(WmRetire *r, WmFenceDone done, WmFenceFree freeFence, WmRelease release,
                    void *user) {
    while (r->start != r->end) {
        WmHeldFrame *f = &r->q[r->start % WM_MAX_PREV_FRAMES];
        if (f->fence) {
            bool signalled = done(f->fence, user);
            if (!signalled && r->end - r->start < WM_MAX_PREV_FRAMES) break;
            if (freeFence) freeFence(f->fence, user);
            f->fence = 0;
        }
        for (int i = f->count - 1; i >= 0; i--) release(f->ids[i], user);
        f->count = 0;
        r->start++;
    }
}

bool wm_retire_push(WmRetire *r, uintptr_t fence, const int *ids, int n) {
    if (n > WM_MAX_HELD || n < 0 || r->end - r->start >= WM_MAX_PREV_FRAMES) return false;
    WmHeldFrame *f = &r->q[r->end % WM_MAX_PREV_FRAMES];
    f->fence = fence;
    f->count = n;
    if (n) memcpy(f->ids, ids, (size_t)n * sizeof *ids);
    r->end++;
    return true;
}

WmLayerKind wm_layer_kind(int shape) {
    switch (shape) {
    case 1: return WM_LAYER_QUAD;
    case 2: case 3: return WM_LAYER_CYLINDER;
    case 12: case 13: return WM_LAYER_EQUIRECT;
    case 14: return WM_LAYER_SCREEN;
    default: return WM_LAYER_NONE;
    }
}

int wm_layer_quality_flags(int supersampling, int sharpening) {
    static const int ss[3] = {0, 1, 2}, sh[3] = {0, 4, 8};
    if (supersampling < 0 || supersampling > 2 || sharpening < 0 || sharpening > 2) return -1;
    return ss[supersampling] | sh[sharpening];
}

int wm_equirect_mapping(int shape, int layout) {
    static const int m360[3] = {1, 3, 2}, m180[3] = {4, 6, 5};
    if (layout < 0 || layout > 2) return 0;
    if (shape == 12) return m360[layout];
    if (shape == 13) return m180[layout];
    return 0;
}
