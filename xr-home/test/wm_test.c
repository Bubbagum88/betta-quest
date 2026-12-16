/* Host tests for xr-home/src/main/cpp/wm (run by xr-home/test/run.sh).
 * Expected values are worked by hand from spec 47's formulas, not taken
 * from the code under test. */
#include "../src/main/cpp/wm/wm_geom.h"

#include <math.h>
#include <stdio.h>

static int fails;
#define CHECK(c) do { if (!(c)) { printf("FAIL %s:%d %s\n", __FILE__, __LINE__, #c); fails++; } } while (0)
#define NEAR(a, b, e) CHECK(fabsf((float)(a) - (float)(b)) <= (e))

static const WmPose ID = {{0, 0, 0, 1}, {0, 0, 0}};
static const WmCrop FULL = {0, 0, 1, 1};

static void density(void) {
    WmDensity d = wm_density(NULL, NULL, false, 0, 0);
    NEAR(d.ppd, 16, 0); NEAR(d.layoutScale, 1, 0);
    d = wm_density("20", "1.5", false, 0, 0);
    NEAR(d.ppd, 20, 0); NEAR(d.layoutScale, 1.5f, 1e-6f);
    d = wm_density("abc", "", false, 0, 0);
    NEAR(d.ppd, 16, 0);
    d = wm_density("20", "1.5", true, 40, 0.5f);   /* override clamps */
    NEAR(d.ppd, 26, 0); NEAR(d.layoutScale, 1, 0);
    d = wm_density(NULL, NULL, true, 5, 3.f);
    NEAR(d.ppd, 13, 0); NEAR(d.layoutScale, 2, 0);

    d = wm_density(NULL, NULL, false, 0, 0);
    /* 1024 px at 16 ppd = 64 degrees; at r = 1 m, 1.117 m of arc */
    NEAR(1024 * wm_px_angle(&d), 64.f * 3.14159265f / 180.f, 1e-4f);
    NEAR(1024 * wm_px_metres(&d, 1.f), 1.1170f, 1e-3f);
    NEAR(1024 * wm_px_metres(&d, 2.f), 2.2340f, 1e-3f);
    CHECK(wm_metres_to_px(&d, 1.f, 1.f, 1.1170107f) == 1024);
    CHECK(wm_dp_to_px(&d, 24) == 24);
}

static void flat(void) {
    WmDensity d = wm_density(NULL, NULL, false, 0, 0);
    WmPose pose = {{0, 0, 0, 1}, {0, 1.5f, -2.f}};
    WmPresentation p;
    CHECK(wm_present(&d, WM_SHAPE_FLAT, 1024, 640, 2.f, 1.f, FULL, pose, &p));
    NEAR(p.widthM, 2.2340f, 1e-3f);
    NEAR(p.heightM, 2.2340f * 640.f / 1024.f, 1e-3f);
    float u, v;
    WmVec3 h;
    /* straight at the centre */
    CHECK(wm_hit(&p, (WmVec3){0, 1.5f, 0}, (WmVec3){0, 0, -1}, 10, &u, &v, &h));
    NEAR(u, 0.5f, 1e-5f); NEAR(v, 0.5f, 1e-5f); NEAR(h.z, -2.f, 1e-5f);
    /* a quarter of the width right and up: u 0.75, v 0.25 */
    CHECK(wm_hit(&p, (WmVec3){p.widthM / 4, 1.5f + p.heightM / 4, 0}, (WmVec3){0, 0, -1}, 10, &u, &v, NULL));
    NEAR(u, 0.75f, 1e-4f); NEAR(v, 0.25f, 1e-4f);
    /* too short a ray, and a miss off the side */
    CHECK(!wm_hit(&p, (WmVec3){0, 1.5f, 0}, (WmVec3){0, 0, -1}, 1.5f, &u, &v, NULL));
    CHECK(!wm_hit(&p, (WmVec3){5, 1.5f, 0}, (WmVec3){0, 0, -1}, 10, &u, &v, NULL));
    /* zero size */
    CHECK(!wm_present(&d, WM_SHAPE_FLAT, 0, 640, 2.f, 1.f, FULL, pose, &p));

    /* crop: show the right half only; the shown part stays where it was */
    CHECK(wm_present(&d, WM_SHAPE_FLAT, 1024, 640, 2.f, 1.f, (WmCrop){0.5f, 0, 0.5f, 1}, pose, &p));
    NEAR(p.widthM, 2.2340f / 2, 1e-3f);
    NEAR(p.pose.p.x, 2.2340f / 4, 1e-3f);
}

static void cylinder(void) {
    WmDensity d = wm_density(NULL, NULL, false, 0, 0);
    WmPresentation p;
    /* 1024 px landscape cylinder, r 1.5, centred ahead at eye height 0 */
    CHECK(wm_present(&d, WM_SHAPE_CYL_LANDSCAPE, 1024, 512, 1.5f, 1.f, FULL, ID, &p));
    NEAR(p.centralAngle, 64.f * 3.14159265f / 180.f, 1e-4f);
    float u, v;
    WmVec3 h;
    CHECK(wm_hit(&p, (WmVec3){0, 0, 0}, (WmVec3){0, 0, -1}, 5, &u, &v, &h));
    NEAR(u, 0.5f, 1e-5f); NEAR(v, 0.5f, 1e-5f); NEAR(h.z, -1.5f, 1e-5f);
    /* 16 degrees right of centre = a quarter of 64: u 0.75 */
    float a = 16.f * 3.14159265f / 180.f;
    CHECK(wm_hit(&p, (WmVec3){0, 0, 0}, (WmVec3){sinf(a), 0, -cosf(a)}, 5, &u, &v, NULL));
    NEAR(u, 0.75f, 1e-4f);
    /* 40 degrees is past the 32-degree half arc */
    a = 40.f * 3.14159265f / 180.f;
    CHECK(!wm_hit(&p, (WmVec3){0, 0, 0}, (WmVec3){sinf(a), 0, -cosf(a)}, 5, &u, &v, NULL));
    /* from outside the circle: no hit (inside-out only) */
    CHECK(!wm_hit(&p, (WmVec3){0, 0, 3}, (WmVec3){0, 0, -1}, 10, &u, &v, NULL));
    /* portrait: texture axes swap as in VrShell (u' = v, v' = 1 - u) */
    CHECK(wm_present(&d, WM_SHAPE_CYL_PORTRAIT, 512, 1024, 1.5f, 1.f, FULL, ID, &p));
    NEAR(p.centralAngle, 64.f * 3.14159265f / 180.f, 1e-4f);
    a = 16.f * 3.14159265f / 180.f;
    CHECK(wm_hit(&p, (WmVec3){0, 0, 0}, (WmVec3){sinf(a), 0, -cosf(a)}, 5, &u, &v, NULL));
    NEAR(u, 0.5f, 1e-4f); NEAR(v, 0.25f, 1e-4f);
}

static void resize(void) {
    WmResizeLimits l = wm_resize_limits(NULL);
    CHECK(l.minW == 320 && l.maxW == 1600 && l.minH == 500 && l.maxH == 960);
    l = wm_resize_limits("400,1200,520,900");
    CHECK(l.minW == 400 && l.maxW == 1200 && l.minH == 520 && l.maxH == 900);
    l = wm_resize_limits("100,3000,100,3000");
    CHECK(l.minW == 320 && l.maxW == 1600 && l.minH == 500 && l.maxH == 960);
    l = wm_resize_limits("800,1600,500,960");            /* the Store's */
    CHECK(l.minW == 800 && l.maxW == 1600);
    l = wm_resize_limits("400,1200,520");                /* three: ignored */
    CHECK(l.minW == 320 && l.maxW == 1600);
    l = wm_resize_limits("400,x,520,900");               /* bad int: ignored */
    CHECK(l.minW == 320);
    l = wm_resize_limits("400,0,520,0");                 /* 0 max = cap */
    CHECK(l.maxW == 1600 && l.maxH == 960);
    int w = 2000, h = 100;
    l = wm_resize_limits(NULL);
    wm_resize_clamp(&l, &w, &h);
    CHECK(w == 1600 && h == 500);

    WmDensity d = wm_density(NULL, "2.0", false, 0, 0);
    /* 48 px of 960 = 0.05 */
    CHECK(wm_on_resize_edge(&d, 960, 0.04f));
    CHECK(!wm_on_resize_edge(&d, 960, 0.06f));
    CHECK(wm_on_resize_edge(&d, 960, 0.96f));
    CHECK(!wm_on_resize_edge(&d, 960, 0.5f));
}

static void side_by_side(void) {
    WmDensity d = wm_density(NULL, NULL, false, 0, 0);
    int w[3] = {1000, 800, 600}, off[3];
    float yaw[3];
    /* none resizing: middle at 0; left = 400 + 20 + 500 = 920; right =
     * -(400 + 20 + 300) = -720 */
    wm_side_by_side(&d, w, 3, -1, 0, 20, off, yaw);
    CHECK(off[1] == 0 && off[0] == 920 && off[2] == -720);
    NEAR(yaw[0], 920 * 2 * 3.14159265f / (16 * 360), 1e-5f);
    /* window 0 resizing, held at 300: 1 = 300 - (500+20) - 400 = -620;
     * 2 = -620 - 400 - 20 - 300 = -1340 */
    wm_side_by_side(&d, w, 3, 0, 300, 20, off, yaw);
    CHECK(off[0] == 300 && off[1] == -620 && off[2] == -1340);

    int h[3] = {500, 0, 500};
    wm_side_by_side(&d, w, 3, -1, 0, 20, off, yaw);
    WmBounds b = wm_desktop_bounds(&d, 1.f, off, w, h, 3);
    float pa = 2 * 3.14159265f / (16 * 360);
    NEAR(b.yawMax, (920 + 500 + 16) * pa, 1e-4f);
    NEAR(b.yawMin, (-720 - 300 - 16) * pa, 1e-4f);
    /* the empty middle monitor counts as 500 dp tall */
    NEAR(b.yMax, (250 + 16) * 1.f * 2 * 3.14159265f / (16 * 360), 1e-4f);
}

static void adapt_fade(void) {
    WmAdapt a;
    CHECK(wm_adapt_init(&a, 1.5f, 0.5f));
    NEAR(a.handleRadius, 0.7f, 1e-6f);
    CHECK(!wm_adapt_init(&a, 0.3f, 0.5f));
    NEAR(a.radius, 0.5f, 0);

    WmFade f = {0.f, 0.25f, 0.0};
    /* a 1 s hitch steps only 1/30 s: 0.1333 */
    CHECK(!wm_fade_step(&f, 1.f, 1.0));
    NEAR(f.value, (1.f / 30.f) / 0.25f, 1e-5f);
    /* a tiny step counts as 10 ms */
    float before = f.value;
    wm_fade_step(&f, 1.f, 1.0001);
    NEAR(f.value - before, 0.01f / 0.25f, 1e-5f);
    for (int i = 0; i < 100; i++) wm_fade_step(&f, 1.f, 1.0001 + 0.02 * (i + 1));
    NEAR(f.value, 1.f, 0);
    WmFade s = {0.3f, 0.f, 0.0};
    CHECK(wm_fade_step(&s, 0.f, 5.0));
}

int main(void) {
    density();
    flat();
    cylinder();
    resize();
    side_by_side();
    adapt_fade();
    if (fails) { printf("wm_test: %d failed\n", fails); return 1; }
    printf("wm_test: all passed\n");
    return 0;
}
