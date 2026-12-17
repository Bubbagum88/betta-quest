/*
 * Betta window manager: pointer rays, picking, grabbing and dragging.
 *
 * Behaviour matches VrShell's native input (libshell.so: Shaka
 * preprocessors, RayCollider, DragDropController; notes per function in
 * docs/vrshell-native-port/CHECKLIST.md). Betta's own code and names.
 * Pure C on top of wm_geom.h, tested on a PC (xr-home/test/wm_test.c).
 */
#ifndef BETTA_WM_INPUT_H
#define BETTA_WM_INPUT_H

#include "wm_geom.h"

#ifdef __cplusplus
extern "C" {
#endif

/* Every pointer ray VrShell casts (controller, hand, head, mouse, grip
 * grab) is a 100 m segment forward (-Z) from its pose. */
#define WM_RAY_MAX_DIST 100.0f

/* The segment's start and direction for a pointer pose. */
void wm_ray_from_pose(WmPose pose, WmVec3 *start, WmVec3 *dir);

/* Picks one hit from several, VrShell's rule: highest score wins; while
 * the best so far scores 0 any later hit replaces it. Returns the index or
 * -1 for none. Betta scores a hit by nearness (wm_hit_score). */
int wm_pick_best(const float *scores, int n);
float wm_hit_score(float distance); /* > 0, larger when nearer */

/* ---- grabbing ---- */

/* What a surface lets a pointer do. A window's body is grip-grabbable
 * (grab anywhere with the grip); the drag handle under the bar is
 * click-grabbable (point and hold the trigger). */
enum {
    WM_SURF_CLICK = 1,      /* plain press/release goes to the panel */
    WM_SURF_CLICK_GRAB = 2, /* trigger press starts a drag */
    WM_SURF_GRIP_GRAB = 4,  /* grip press starts a drag */
};

typedef enum { WM_GRAB_NONE, WM_GRAB_TRIGGER, WM_GRAB_GRIP } WmGrabKind;

/* Which grab (if any) a fresh press starts on a surface. A grip press only
 * grabs grip-grabbable surfaces; a trigger press grabs click-grab ones. */
WmGrabKind wm_grab_start(int surfaceFlags, bool triggerPressed, bool gripPressed);

/* ---- dragging ---- */

/* The shape a dragged thing moves on, in the drag frame (Y up, the user at
 * the origin). VrShell's numbering. */
typedef enum {
    WM_DRAG_DISC = 0,      /* not supported for offsets (as in VrShell) */
    WM_DRAG_CYLINDER = 1,  /* windows: yaw around the user + height */
    WM_DRAG_PLANE = 2,     /* horizontal plane: x and z */
    WM_DRAG_SILO = 3,      /* not supported for offsets (as in VrShell) */
    WM_DRAG_SPHERE = 4,    /* yaw + pitch */
} WmDragShape;

typedef struct {
    WmDragShape shape;
    WmPose frame;      /* drag frame in world space */
    float radius;      /* cylinder/sphere radius; plane: height of the plane */
    WmVec3 grabLocal;  /* where the ray met the shape at grab time */
    float lastX;       /* last offset x, for unwrapping across +-pi */
    bool active;
} WmDrag;

/* Starts a drag where the ray meets the shape. False (no drag) when the ray
 * misses it. */
bool wm_drag_begin(WmDrag *g, WmDragShape shape, WmPose frame, float radius,
                   WmVec3 start, WmVec3 dir);

/* Offset since the grab: cylinder = (yaw radians, height metres), plane =
 * (x, z) metres, sphere = (yaw, pitch) radians. Yaw is positive to the
 * left and is unwrapped so it never jumps by 2 pi between frames. Returns
 * false and ends the drag when the ray no longer meets the shape (VrShell
 * logs "user is outside drag shape" and aborts). */
bool wm_drag_update(WmDrag *g, WmVec3 start, WmVec3 dir, float *dx, float *dy);

void wm_drag_end(WmDrag *g);

/* Pose of a dragged item that floats over the surface under the pointer
 * (VrShell's external drag, e.g. an app icon): `pullBack` metres back
 * along the ray from the hit, facing the user (its +Z against the ray,
 * +Y toward `up`). When the ray is within 0.9999 of parallel to `up` the
 * rotation is left as identity, as VrShell does. VrShell eases later
 * frames toward this pose; the easing curve is not ported. */
WmPose wm_drag_item_pose(WmVec3 hit, WmVec3 rayDir, WmVec3 up, float pullBack);

/* Where a dragged item goes when the ray hits nothing: on the far-field
 * cylinder (vertical axis through the origin of the frame the ray is
 * given in, radius = the environment's far-field radius). `normal`
 * points away from the axis, so it can be passed as the ray direction to
 * wm_drag_item_pose (VrShell does the same). If that point is under 0.1 m high it slides along the ray up to
 * 0.1 m, as VrShell does. False when the ray never leaves the cylinder
 * (it starts outside, or runs straight up/down). */
bool wm_drag_far_field(WmVec3 start, WmVec3 dir, float radius, WmVec3 *pos, WmVec3 *normal);

/* ---- drop targets ---- */

/* Tracks which drop target the dragged thing is over; reports exit of the
 * old one and enter of the new one in that order, as VrShell does. Ids are
 * caller's; -1 = none. */
typedef struct { int current; } WmDropTracker;

typedef struct { int exited; int entered; } WmDropChange;

WmDropChange wm_drop_update(WmDropTracker *t, int targetUnderPointer);

#ifdef __cplusplus
}
#endif
#endif
