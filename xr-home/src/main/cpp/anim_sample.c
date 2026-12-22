/* See anim_sample.h. */
#include "anim_sample.h"

#include <math.h>
#include <string.h>
#include <strings.h>

AnimInterp anim_interp_from_name(const char *name) {
    if (!name) return ANIM_LINEAR;
    if (!strcasecmp(name, "STEP")) return ANIM_STEP;
    if (!strcasecmp(name, "CUBICSPLINE")) return ANIM_CUBIC;
    return ANIM_LINEAR;   /* LINEAR, and CATMULLROMSPLINE (guess) */
}

float anim_loop_time(const float *times, size_t n, float t) {
    if (n == 0) return 0.f;
    float t0 = times[0], len = times[n - 1] - t0;
    if (n == 1 || len <= 0.f) return t0;
    float r = fmodf(t - t0, len);
    if (r < 0.f) r += len;
    return t0 + r;
}

static void normalize4(float *q) {
    float l = sqrtf(q[0] * q[0] + q[1] * q[1] + q[2] * q[2] + q[3] * q[3]);
    if (l > 0.f) for (int i = 0; i < 4; i++) q[i] /= l;
}

static void slerp(const float *a, const float *b, float u, float *out) {
    float bb[4] = {b[0], b[1], b[2], b[3]};
    float d = a[0] * b[0] + a[1] * b[1] + a[2] * b[2] + a[3] * b[3];
    if (d < 0.f) { d = -d; for (int i = 0; i < 4; i++) bb[i] = -bb[i]; }
    float s0, s1;
    if (d > 0.9995f) { s0 = 1.f - u; s1 = u; }       /* nearly parallel: lerp */
    else {
        float th = acosf(d), st = sinf(th);
        s0 = sinf((1.f - u) * th) / st;
        s1 = sinf(u * th) / st;
    }
    for (int i = 0; i < 4; i++) out[i] = s0 * a[i] + s1 * bb[i];
    normalize4(out);
}

bool anim_sample(const float *times, const float *values, size_t n, int dim, bool rotation,
                 AnimInterp mode, float t, float *out) {
    if (n == 0 || dim < 1 || dim > 4 || !times || !values || !out) return false;
    size_t stride = mode == ANIM_CUBIC ? (size_t)dim * 3 : (size_t)dim;
    size_t vo = mode == ANIM_CUBIC ? (size_t)dim : 0;    /* offset of the value inside a cubic key */
    if (n == 1 || t <= times[0]) { memcpy(out, values + vo, sizeof(float) * dim); return true; }
    if (t >= times[n - 1]) { memcpy(out, values + (n - 1) * stride + vo, sizeof(float) * dim); return true; }
    size_t k = 0;                                         /* last key with times[k] <= t */
    while (k + 2 < n && times[k + 1] <= t) k++;
    float dt = times[k + 1] - times[k];
    float u = dt > 0.f ? (t - times[k]) / dt : 0.f;
    const float *a = values + k * stride, *b = values + (k + 1) * stride;
    if (mode == ANIM_STEP) { memcpy(out, a, sizeof(float) * dim); return true; }
    if (mode == ANIM_LINEAR) {
        if (rotation && dim == 4) slerp(a, b, u, out);
        else for (int i = 0; i < dim; i++) out[i] = a[i] + (b[i] - a[i]) * u;
        return true;
    }
    /* CUBICSPLINE, glTF Hermite: p0 = a value, m0 = a out-tangent, p1 = b value, m1 = b in-tangent. */
    float u2 = u * u, u3 = u2 * u;
    float h00 = 2 * u3 - 3 * u2 + 1, h10 = u3 - 2 * u2 + u, h01 = -2 * u3 + 3 * u2, h11 = u3 - u2;
    for (int i = 0; i < dim; i++) {
        float p0 = a[dim + i], m0 = a[2 * dim + i] * dt, p1 = b[dim + i], m1 = b[i] * dt;
        out[i] = h00 * p0 + h10 * m0 + h01 * p1 + h11 * m1;
    }
    if (rotation && dim == 4) normalize4(out);
    return true;
}
