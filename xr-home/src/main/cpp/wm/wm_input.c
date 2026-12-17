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

static WmVec3 cross3(WmVec3 a, WmVec3 b) {
    WmVec3 r = {a.y * b.z - a.z * b.y, a.z * b.x - a.x * b.z, a.x * b.y - a.y * b.x};
    return r;
}

/* Quaternion from an orthonormal basis given as columns x, y, z. */
static WmQuat quat_from_basis(WmVec3 x, WmVec3 y, WmVec3 z) {
    WmQuat q;
    float t = x.x + y.y + z.z;
    if (t > 0.f) {
        float s = sqrtf(t + 1.f) * 2.f;
        q.w = 0.25f * s;
        q.x = (y.z - z.y) / s;
        q.y = (z.x - x.z) / s;
        q.z = (x.y - y.x) / s;
    } else if (x.x > y.y && x.x > z.z) {
        float s = sqrtf(1.f + x.x - y.y - z.z) * 2.f;
        q.w = (y.z - z.y) / s;
        q.x = 0.25f * s;
        q.y = (y.x + x.y) / s;
        q.z = (z.x + x.z) / s;
    } else if (y.y > z.z) {
        float s = sqrtf(1.f + y.y - x.x - z.z) * 2.f;
        q.w = (z.x - x.z) / s;
        q.x = (y.x + x.y) / s;
        q.y = 0.25f * s;
        q.z = (z.y + y.z) / s;
    } else {
        float s = sqrtf(1.f + z.z - x.x - y.y) * 2.f;
        q.w = (x.y - y.x) / s;
        q.x = (z.x + x.z) / s;
        q.y = (z.y + y.z) / s;
        q.z = 0.25f * s;
    }
    return q;
}

WmPose wm_drag_item_pose(WmVec3 hit, WmVec3 rayDir, WmVec3 up, float pullBack) {
    WmPose p;
    p.p.x = hit.x - rayDir.x * pullBack;
    p.p.y = hit.y - rayDir.y * pullBack;
    p.p.z = hit.z - rayDir.z * pullBack;
    p.q.x = p.q.y = p.q.z = 0.f;
    p.q.w = 1.f;
    float d = rayDir.x * up.x + rayDir.y * up.y + rayDir.z * up.z;
    if (d < -0.9999f || d > 0.9999f) return p;
    WmVec3 x = cross3(rayDir, up);
    float l = sqrtf(x.x * x.x + x.y * x.y + x.z * x.z);
    if (l > 0.f) { x.x /= l; x.y /= l; x.z /= l; }
    WmVec3 y = cross3(x, rayDir);
    WmVec3 z = {-rayDir.x, -rayDir.y, -rayDir.z};
    p.q = quat_from_basis(x, y, z);
    return p;
}

bool wm_drag_far_field(WmVec3 start, WmVec3 dir, float radius, WmVec3 *pos, WmVec3 *normal) {
    float a = dir.x * dir.x + dir.z * dir.z;
    float b = 2.f * (start.x * dir.x + start.z * dir.z);
    float c = start.x * start.x + start.z * start.z - radius * radius;
    if (radius <= 0.f || a <= 0.f || c >= 0.f) return false;
    float t = (-b + sqrtf(b * b - 4.f * a * c)) / (2.f * a);
    WmVec3 p = {start.x + dir.x * t, start.y + dir.y * t, start.z + dir.z * t};
    WmVec3 n = {p.x / radius, 0.f, p.z / radius};
    if (p.y < 0.1f && dir.y != 0.f) {
        float k = (0.1f - p.y) / dir.y; /* VrShell steps along the ray */
        p.x += dir.x * k;
        p.y = 0.1f;
        p.z += dir.z * k;
    }
    if (pos) *pos = p;
    if (normal) *normal = n;
    return true;
}
