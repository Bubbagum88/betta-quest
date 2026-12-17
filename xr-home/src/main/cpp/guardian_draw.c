/* Guardian boundary drawing rules; see guardian_draw.h for sources. */
#include "guardian_draw.h"

#include <math.h>

float gd_smoothstep(float e0, float e1, float x) {
    if (e0 == e1) return x < e0 ? 0.f : 1.f;
    float t = (x - e0) / (e1 - e0);
    if (t < 0.f) t = 0.f;
    if (t > 1.f) t = 1.f;
    return t * t * (3.f - 2.f * t);
}

float gd_wall_warn(float d) {
    if (d <= GD_WALL_WARN_NEAR) return 1.f;
    if (d >= GD_WALL_WARN_FAR) return 0.f;
    return (GD_WALL_WARN_FAR - d) / (GD_WALL_WARN_FAR - GD_WALL_WARN_NEAR);
}

float gd_wall_band(float d) {
    return d >= GD_WALL_BAND_IN && d <= GD_WALL_BAND_OUT ? 1.f : 0.f;
}

float gd_nearest_device(const float p[3], const float dev[][3], const bool valid[], int n) {
    float best = 10000.f;
    for (int i = 0; i < n; i++) {
        if (!valid[i]) continue;
        float dx = p[0] - dev[i][0], dy = p[1] - dev[i][1], dz = p[2] - dev[i][2];
        float d = sqrtf(dx * dx + dy * dy + dz * dz);
        if (d < best) best = d;
    }
    return best;
}

float gd_floor_ring_alpha(float d, float w) {
    float r1 = 0.45f + 0.3f * w, r2 = 0.65f + 0.3f * w;
    float r3 = 1.1f + w, r4 = 1.35f + w;
    return gd_smoothstep(r1, r2, d) - gd_smoothstep(r3, r4, d);
}

static float edge_of(float t) {
    float f = t + 0.5f - floorf(t + 0.5f);
    return fabsf(f - 0.5f);
}

float gd_grid_alpha(float u, float v, float thickness, float hole, float fg, float bg, float delta) {
    float ex = edge_of(u), ey = edge_of(v);
    float lo = ex < ey ? ex : ey, hi = ex > ey ? ex : ey;
    float a = gd_smoothstep(thickness - delta, thickness + delta, lo);
    float b = gd_smoothstep(hole * 0.5f - delta, hole * 0.5f + delta, hi);
    return fg + (bg - fg) * (a > b ? a : b);
}

float gd_line_alpha(float v, float fade) {
    return 1.f - gd_smoothstep(fade, 0.5f, fabsf(v - 0.5f));
}

float gd_marker_weight(float d) {
    if (d <= GD_MARK_SOLID) return 1.f;
    return 1.f - gd_smoothstep(GD_MARK_INNER, GD_MARK_OUTER, d);
}

GdWallParams gd_wall_defaults(void) {
    /* Guesses, not stock values: a 2 m wall in 7 rows, tiles 0.5 m wide,
     * lit from the same 0.45 m the wall turns red at. */
    return (GdWallParams){
        .uPerMetre = 2.f, .wholeEps = 1e-3f, .keepEps = 0.01f, .rowHeight = 2.f / GD_WALL_ROWS,
        .reach = GD_WALL_WARN_FAR, .minRadius = GD_WALL_BAND_IN, .rowLow = 0.f, .rowHigh = 0.f,
    };
}

int gd_wall_loop(const float *xz, int n, const GdWallParams *p, float *out, int maxOut) {
    if (n < 3 || !xz || !p || !out) return 0;
    int m = 0;
    for (int i = 0; i < n; i++) {
        if (m >= maxOut) return 0;
        out[3 * m] = xz[2 * i]; out[3 * m + 1] = xz[2 * i + 1]; out[3 * m + 2] = 0.f; m++;
    }
    if (m >= maxOut) return 0;
    out[3 * m] = xz[0]; out[3 * m + 1] = xz[1]; m++;   /* closing point */
    /* U = running length * uPerMetre. */
    float u = 0.f;
    for (int i = 1; i < m; i++) {
        float dx = out[3 * i] - out[3 * (i - 1)], dz = out[3 * i + 1] - out[3 * (i - 1) + 1];
        u += sqrtf(dx * dx + dz * dz) * p->uPerMetre;
        out[3 * i + 2] = u;
    }
    /* Whole repeats around the loop (read). Stock adds the leftover to each
     * edge's U step; scaling every U by the same factor spreads it the same
     * way along the length. */
    float whole = roundf(u);
    if (whole < 1.f) whole = 1.f;
    if (u > 0.f && fabsf(u - whole) > p->wholeEps) {
        float s = whole / u;
        for (int i = 1; i < m; i++) out[3 * i + 2] *= s;
    }
    return m;
}

bool gd_tile_lit(const GdWallParams *p, float planeDist, float along, float segLen, float yRel, int r) {
    if (r < 0 || r >= GD_WALL_ROWS) return false;
    if (fabsf(planeDist) > p->reach) return false;
    float dist = sqrtf(p->minRadius * p->minRadius + planeDist * planeDist);
    if (along < -dist || along > segLen + dist) return false;
    float lo = p->rowHeight * r + p->rowLow - dist;
    float hi = p->rowHeight * (r + 1) + p->rowHigh + dist;
    return yRel >= lo && yRel <= hi;
}
