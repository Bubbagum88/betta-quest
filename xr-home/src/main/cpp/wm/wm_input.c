/* Betta window manager input. See wm_input.h. */
#include "wm_input.h"

#include <math.h>
#include <string.h>

#define PI 3.14159265358979323846f
#define TAU (2.f * PI)

void wm_ray_from_pose(WmPose pose, WmVec3 *start, WmVec3 *dir) {
    WmVec3 f = {0.f, 0.f, -1.f};
    *start = pose.p;
    *dir = wm_qrot(pose.q, f);
}

int wm_pick_best(const float *scores, int n) {
    int best = -1;
    float bestScore = 0.f;
    for (int i = 0; i < n; i++) {
        if (bestScore < scores[i] || bestScore == 0.f) {
            best = i;
            bestScore = scores[i];
        }
    }
    return best;
}

float wm_hit_score(float distance) {
    if (distance < 0.f) distance = 0.f;
    return 1.f / (1.f + distance);
}

WmGrabKind wm_grab_start(int flags, bool trigger, bool grip) {
    if (grip && (flags & WM_SURF_GRIP_GRAB)) return WM_GRAB_GRIP;
    if (trigger && (flags & WM_SURF_CLICK_GRAB)) return WM_GRAB_TRIGGER;
    return WM_GRAB_NONE;
}

/* Where the ray (in drag-frame space) meets the shape, from inside for
 * the round shapes. */
static bool meet(WmDragShape shape, float radius, WmVec3 a, WmVec3 d, WmVec3 *out) {
    float t;
    switch (shape) {
    case WM_DRAG_CYLINDER: {
        float qa = d.x * d.x + d.z * d.z;
        float qb = 2.f * (a.x * d.x + a.z * d.z);
        float qc = a.x * a.x + a.z * a.z - radius * radius;
        float disc = qb * qb - 4.f * qa * qc;
        if (qa <= 1e-12f || disc < 0.f) return false;
        t = (-qb + sqrtf(disc)) / (2.f * qa);
        break;
    }
    case WM_DRAG_SPHERE: {
        float qa = d.x * d.x + d.y * d.y + d.z * d.z;
        float qb = 2.f * (a.x * d.x + a.y * d.y + a.z * d.z);
        float qc = a.x * a.x + a.y * a.y + a.z * a.z - radius * radius;
        float disc = qb * qb - 4.f * qa * qc;
        if (qa <= 1e-12f || disc < 0.f) return false;
        t = (-qb + sqrtf(disc)) / (2.f * qa);
        break;
    }
    case WM_DRAG_PLANE:
        if (fabsf(d.y) < 1e-6f) return false;
        t = (radius - a.y) / d.y;
        break;
    default:
        return false;
    }
    if (t <= 0.f || t > WM_RAY_MAX_DIST) return false;
    out->x = a.x + d.x * t;
    out->y = a.y + d.y * t;
    out->z = a.z + d.z * t;
    return true;
}

/* The point as the shape's two drag coordinates. */
static void coords(WmDragShape shape, WmVec3 p, float *x, float *y) {
    switch (shape) {
    case WM_DRAG_CYLINDER:
        *x = atan2f(-p.x, -p.z);
        *y = p.y;
        break;
    case WM_DRAG_PLANE:
        *x = p.x;
        *y = p.z;
        break;
    case WM_DRAG_SPHERE:
        *x = atan2f(-p.x, -p.z);
        *y = atan2f(p.y, sqrtf(p.x * p.x + p.z * p.z));
        break;
    default:
        *x = *y = 0.f;
    }
}

static float wrap_pi(float a) {
    a = fmodf(a + PI, TAU);
    if (a < 0.f) a += TAU;
    return a - PI;
}

bool wm_drag_begin(WmDrag *g, WmDragShape shape, WmPose frame, float radius,
                   WmVec3 start, WmVec3 dir) {
    memset(g, 0, sizeof *g);
    WmVec3 a = wm_to_local(&frame, start);
    WmVec3 d = wm_qrot((WmQuat){-frame.q.x, -frame.q.y, -frame.q.z, frame.q.w}, dir);
    WmVec3 p;
    if (!meet(shape, radius, a, d, &p)) return false;
    g->shape = shape;
    g->frame = frame;
    g->radius = radius;
    g->grabLocal = p;
    g->active = true;
    return true;
}

bool wm_drag_update(WmDrag *g, WmVec3 start, WmVec3 dir, float *dx, float *dy) {
    if (!g->active) return false;
    WmVec3 a = wm_to_local(&g->frame, start);
    WmVec3 d = wm_qrot((WmQuat){-g->frame.q.x, -g->frame.q.y, -g->frame.q.z, g->frame.q.w}, dir);
    WmVec3 p;
    if (!meet(g->shape, g->radius, a, d, &p)) {
        g->active = false; /* outside the drag shape: abort */
        return false;
    }
    float x1, y1, x0, y0;
    coords(g->shape, p, &x1, &y1);
    coords(g->shape, g->grabLocal, &x0, &y0);
    float x = x1 - x0, y = y1 - y0;
    if (g->shape != WM_DRAG_PLANE) {
        x = wrap_pi(x);
        /* keep within pi of last frame's value, by whole turns */
        x += roundf((g->lastX - x) / TAU) * TAU;
    }
    g->lastX = x;
    *dx = x;
    *dy = y;
    return true;
}

void wm_drag_end(WmDrag *g) { g->active = false; }

WmDropChange wm_drop_update(WmDropTracker *t, int target) {
    WmDropChange c = {-1, -1};
    if (target != t->current) {
        c.exited = t->current;
        c.entered = target;
        t->current = target;
    }
    return c;
}
