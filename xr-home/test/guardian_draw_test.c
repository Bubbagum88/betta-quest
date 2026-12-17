/* Host tests for xr-home/src/main/cpp/guardian_draw.c (run by run.sh).
 * Expected values are worked by hand from the read rules in
 * guardian_draw.h (smoothstep midpoint = 0.5), not from the code. */
#include "../src/main/cpp/guardian_draw.h"

#include <math.h>
#include <stdio.h>

static int fails;
#define CHECK(c) do { if (!(c)) { printf("FAIL %s:%d %s\n", __FILE__, __LINE__, #c); fails++; } } while (0)
#define NEAR(a, b, e) CHECK(fabsf((float)(a) - (float)(b)) <= (e))

static void wall_tint(void) {
    NEAR(gd_wall_warn(0.10f), 1, 0);
    NEAR(gd_wall_warn(0.40f), 1, 0);
    NEAR(gd_wall_warn(0.425f), 0.5f, 1e-5f);   /* halfway through 0.40..0.45 */
    NEAR(gd_wall_warn(0.45f), 0, 0);
    NEAR(gd_wall_warn(3.f), 0, 0);
    NEAR(gd_wall_band(0.21f), 1, 0);
    NEAR(gd_wall_band(0.19f), 0, 0);
    NEAR(gd_wall_band(0.23f), 0, 0);
}

static void nearest(void) {
    const float dev[3][3] = {{0, 1.6f, 0}, {0.3f, 1, -0.2f}, {5, 1, 5}};
    const bool all[3] = {true, true, true}, none[3] = {false, false, false}, far[3] = {false, false, true};
    const float p[3] = {0.3f, 1, 0.3f};
    NEAR(gd_nearest_device(p, dev, all, 3), 0.5f, 1e-5f);    /* left hand, 0.5 m in z */
    NEAR(gd_nearest_device(p, dev, none, 3), 10000, 0);
    NEAR(gd_nearest_device(p, dev, far, 3), sqrtf(4.7f * 4.7f * 2), 1e-4f);
}

static void floor_ring(void) {
    NEAR(gd_floor_ring_alpha(0.2f, 0), 0, 0);        /* inside r1 */
    NEAR(gd_floor_ring_alpha(0.55f, 0), 0.5f, 1e-5f); /* mid r1..r2 */
    NEAR(gd_floor_ring_alpha(0.9f, 0), 1, 1e-6f);     /* r2..r3 */
    NEAR(gd_floor_ring_alpha(1.225f, 0), 0.5f, 1e-5f);/* mid r3..r4 */
    NEAR(gd_floor_ring_alpha(2.f, 0), 0, 0);
    /* w = 1: r1 0.75, r2 0.95, r3 2.1, r4 2.35 */
    NEAR(gd_floor_ring_alpha(0.85f, 1), 0.5f, 1e-5f);
    NEAR(gd_floor_ring_alpha(2.225f, 1), 0.5f, 1e-5f);
}

static void grid_line_marker(void) {
    /* On a u line (edge 0), v between lines: thin line wins -> fg. */
    NEAR(gd_grid_alpha(3.f, 0.25f, 0.05f, 0.8f, 0.9f, 0.1f, 0.01f), 0.9f, 1e-6f);
    /* Middle of a cell, both edges 0.25: past thickness -> bg. */
    NEAR(gd_grid_alpha(0.25f, 0.25f, 0.05f, 0.8f, 0.9f, 0.1f, 0.01f), 0.1f, 1e-6f);
    /* Hole 0.4: half 0.2 < max edge 0.25 -> bg even on a line. */
    NEAR(gd_grid_alpha(0.f, 0.25f, 0.05f, 0.4f, 0.9f, 0.1f, 0.01f), 0.1f, 1e-6f);

    NEAR(gd_line_alpha(0.5f, 0.3f), 1, 0);
    NEAR(gd_line_alpha(0.1f, 0.3f), 0.5f, 1e-5f);   /* |v-0.5| 0.4, mid 0.3..0.5 */
    NEAR(gd_line_alpha(0.f, 0.3f), 0, 0);

    NEAR(gd_marker_weight(0.01f), 1, 0);
    NEAR(gd_marker_weight(0.1f), 1, 0);
    NEAR(gd_marker_weight(0.25f), 0.5f, 1e-5f);
    NEAR(gd_marker_weight(0.4f), 0, 0);
}

static void wall_loop(void) {
    GdWallParams p = gd_wall_defaults();
    p.uPerMetre = 1.f;
    float out[3 * 16];
    /* 2 x 2 m square: 8 m around, already whole -> U 0, 2, 4, 6, 8. */
    const float sq[] = {-1, -1, 1, -1, 1, 1, -1, 1};
    int m = gd_wall_loop(sq, 4, &p, out, 16);
    CHECK(m == 5);
    NEAR(out[2], 0, 0); NEAR(out[5], 2, 1e-5f); NEAR(out[14], 8, 1e-5f);
    NEAR(out[12], -1, 0); NEAR(out[13], -1, 0);   /* closing point = first */
    /* 3-4-5 triangle: 12 m at 0.875/m = 10.5 repeats -> round to 11 (roundf
     * rounds half away), every U scaled by 11/10.5. */
    p.uPerMetre = 0.875f;
    const float tri[] = {0, 0, 3, 0, 3, 4};
    m = gd_wall_loop(tri, 3, &p, out, 16);
    CHECK(m == 4);
    NEAR(out[5], 3 * 0.875f * 11 / 10.5f, 1e-4f);
    NEAR(out[11], 11, 1e-4f);
    CHECK(gd_wall_loop(tri, 2, &p, out, 16) == 0);
    CHECK(gd_wall_loop(tri, 3, &p, out, 3) == 0);   /* room for 3, needs 4 */
}

static void tiles(void) {
    GdWallParams p = gd_wall_defaults();
    p.rowHeight = 0.3f; p.reach = 0.45f; p.minRadius = 0.2f; p.rowLow = 0; p.rowHigh = 0;
    /* At the wall plane dist = 0.2: row 2 spans 0.6..0.9, widened to 0.4..1.1. */
    CHECK(gd_tile_lit(&p, 0, 1, 2, 0.45f, 2));
    CHECK(gd_tile_lit(&p, 0, 1, 2, 1.05f, 2));
    CHECK(!gd_tile_lit(&p, 0, 1, 2, 1.15f, 2));
    /* 0.15 m off: dist = 0.25 -> 0.35..1.15 */
    CHECK(gd_tile_lit(&p, 0.15f, 1, 2, 1.12f, 2));
    CHECK(!gd_tile_lit(&p, 0.5f, 1, 2, 0.7f, 2));   /* past reach */
    CHECK(gd_tile_lit(&p, 0, -0.15f, 2, 0.7f, 2));  /* just before the segment */
    CHECK(!gd_tile_lit(&p, 0, -0.25f, 2, 0.7f, 2));
    CHECK(!gd_tile_lit(&p, 0, 1, 2, 0.7f, 7));      /* only rows 0..6 */
}

int main(void) {
    wall_tint();
    nearest();
    floor_ring();
    grid_line_marker();
    wall_loop();
    tiles();
    printf(fails ? "guardian_draw: %d FAILED\n" : "guardian_draw: all passed\n", fails);
    return fails != 0;
}
