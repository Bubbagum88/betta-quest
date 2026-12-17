/*
 * Betta window manager: layer order, the frame state check and keeping a
 * frame's resources alive until the GPU is done with them.
 *
 * Behaviour matches VrShell's compositor (libshell.so Graphics/
 * Compositor.cpp; spec 47 section 6; notes in
 * docs/vrshell-native-port/CHECKLIST.md). Betta's own code. Pure C: the
 * caller supplies fences and the release step, so it runs in host tests.
 */
#ifndef BETTA_WM_LAYERS_H
#define BETTA_WM_LAYERS_H

#include <stdbool.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

/* Thirteen fixed slots, joined in order: slot 0 is drawn at the back,
 * slot 12 at the front. Inside a slot layers keep the order they were
 * added. The names are ours; VrShell's v50 writes only these slots. */
typedef enum {
    WM_SLOT_GUARDIAN_BACK = 0,
    WM_SLOT_ENVIRONMENT = 1,   /* home environment background */
    WM_SLOT_EQUIRECT = 2,      /* 360/180 panel layers, built-in video */
    WM_SLOT_PANELS = 3,        /* ordinary flat and cylinder panels, loading view */
    WM_SLOT_KEYBOARD_HANDS = 6,/* passthrough hands over a tracked keyboard */
    WM_SLOT_SCREEN = 10,       /* panels of the `screen` shape */
    WM_SLOT_GUARDIAN_FRONT = 11,
    WM_SLOT_TOP = 12,          /* system widgets, controller visuals, "on top" layers */
    WM_SLOT_COUNT = 13,
} WmSlot;

#define WM_MAX_FRAME_LAYERS 32

typedef struct {
    int count[WM_SLOT_COUNT];
    int layer[WM_SLOT_COUNT][WM_MAX_FRAME_LAYERS];
} WmLayerList;

void wm_layers_clear(WmLayerList *l);
/* Adds a caller layer id to a slot; false when the slot is full. */
bool wm_layers_add(WmLayerList *l, WmSlot slot, int layerId);
/* Writes ids back to front (what xrEndFrame wants); returns how many. */
int wm_layers_order(const WmLayerList *l, int *out, int max);

/* ---- frame state ---- */

typedef enum { WM_FRAME_UNINIT, WM_FRAME_BEGAN, WM_FRAME_ENDED } WmFrameState;

/* Begin is allowed from Uninitialized or Ended, end only after Begin
 * (VrShell treats anything else as fatal; Betta returns false). */
bool wm_frame_begin(WmFrameState *s);
bool wm_frame_end(WmFrameState *s);

/* ---- keeping old frames alive ---- */

/* VrShell keeps the last two frames' layer resources (swapchains and
 * geometry) behind a GPU fence, so a panel's swapchain outlives its window
 * by up to two frames. */
#define WM_MAX_PREV_FRAMES 2
#define WM_MAX_HELD 64

typedef struct {
    uintptr_t fence;   /* 0 = none */
    int count;
    int ids[WM_MAX_HELD];
} WmHeldFrame;

typedef struct {
    WmHeldFrame q[WM_MAX_PREV_FRAMES];
    unsigned start, end; /* frames start..end-1 are held */
} WmRetire;

typedef bool (*WmFenceDone)(uintptr_t fence, void *user);   /* poll, no wait */
typedef void (*WmRelease)(int id, void *user);
typedef void (*WmFenceFree)(uintptr_t fence, void *user);

/* Frees held frames from the oldest whose fence has signalled. A frame
 * still busy stops the walk, unless both slots are taken: then the oldest
 * is freed anyway so the newest frame always has room. */
void wm_retire_poll(WmRetire *r, WmFenceDone done, WmFenceFree freeFence, WmRelease release,
                    void *user);
/* Holds this frame's resources behind its fence. Call after
 * wm_retire_poll. False if more than WM_MAX_HELD ids (none held, caller
 * must keep them alive itself). */
bool wm_retire_push(WmRetire *r, uintptr_t fence, const int *ids, int n);

#ifdef __cplusplus
}
#endif

/* ---- Layer kind and quality settings --------------------------------- */

/* Which OpenXR layer a panel shape is submitted as. The equirect shapes are
 * submitted as equirect layers (their presentation and hit test stay flat,
 * see wm_present); `screen` has its own layer; other visible shapes are
 * quads (flat) or cylinders. */
typedef enum {
    WM_LAYER_NONE = 0,
    WM_LAYER_QUAD,
    WM_LAYER_CYLINDER,
    WM_LAYER_EQUIRECT,
    WM_LAYER_SCREEN,
} WmLayerKind;

WmLayerKind wm_layer_kind(int shape);

/* Supersampling and sharpening settings of a panel layer: 0 off,
 * 1 normal, 2 quality (names are our reading of VrShell's values 1 and 2;
 * it keeps four separate bits). Returns the XR_FB_composition_layer_settings flag
 * bits (normal supersampling 1, quality supersampling 2, normal sharpening
 * 4, quality sharpening 8), or -1 for a value out of range (VrShell treats
 * that as a configuration error). */
int wm_layer_quality_flags(int supersampling, int sharpening);

/* Equirect mapping of a 360 or 180 layer for its stereo layout (0, 1 or
 * 2, VrShell's three layout values). Returns VrShell's mapping number:
 * 360: layout 0 -> 1, 1 -> 3, 2 -> 2; 180: layout 0 -> 4, 1 -> 6, 2 -> 5.
 * 0 for a shape that is not equirect or a layout out of range (VrShell
 * aborts there). */
int wm_equirect_mapping(int shape, int layout);

#endif
