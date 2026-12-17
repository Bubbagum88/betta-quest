/* Host tests for xr-home/src/main/cpp/wm (run by xr-home/test/run.sh).
 * Expected values are worked by hand from spec 47's formulas, not taken
 * from the code under test. */
#include "../src/main/cpp/wm/wm_geom.h"
#include "../src/main/cpp/wm/wm_input.h"
#include "../src/main/cpp/wm/wm_layers.h"
#include "../src/main/cpp/wm/wm_desktop.h"
#include "../src/main/cpp/wm/wm_devices.h"

#include <math.h>
#include <stdio.h>
#include <string.h>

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

static void input(void) {
    WmVec3 s, d;
    WmPose p = {{0, 0.38268343f, 0, 0.92387953f}, {1, 2, 3}}; /* 45 deg yaw left */
    wm_ray_from_pose(p, &s, &d);
    NEAR(s.x, 1, 0); NEAR(d.x, -0.70710678f, 1e-5f); NEAR(d.z, -0.70710678f, 1e-5f);

    float sc[4] = {0.2f, 0.9f, 0.5f, 0.9f};
    CHECK(wm_pick_best(sc, 4) == 1);          /* ties keep the first */
    float z[3] = {0, 0, 0};
    CHECK(wm_pick_best(z, 3) == 2);           /* all zero: the last */
    float z2[3] = {0, 0.3f, 0};
    CHECK(wm_pick_best(z2, 3) == 1);
    CHECK(wm_pick_best(z, 0) == -1);
    CHECK(wm_hit_score(0.5f) > wm_hit_score(2.f));

    CHECK(wm_grab_start(WM_SURF_GRIP_GRAB | WM_SURF_CLICK, false, true) == WM_GRAB_GRIP);
    CHECK(wm_grab_start(WM_SURF_GRIP_GRAB | WM_SURF_CLICK, true, false) == WM_GRAB_NONE);
    CHECK(wm_grab_start(WM_SURF_CLICK_GRAB, true, false) == WM_GRAB_TRIGGER);
    CHECK(wm_grab_start(WM_SURF_CLICK_GRAB, false, true) == WM_GRAB_NONE);

    /* cylinder drag, r 2, from the origin: grab straight ahead at y 0,
     * then point 30 deg left and up to y 0.5 on the cylinder */
    WmDrag g;
    WmPose frame = {{0, 0, 0, 1}, {0, 0, 0}};
    CHECK(wm_drag_begin(&g, WM_DRAG_CYLINDER, frame, 2.f, (WmVec3){0, 0, 0}, (WmVec3){0, 0, -1}));
    float a = 30.f * 3.14159265f / 180.f, dx, dy;
    WmVec3 tgt = {-2.f * sinf(a), 0.5f, -2.f * cosf(a)};
    float len = sqrtf(tgt.x * tgt.x + tgt.y * tgt.y + tgt.z * tgt.z);
    CHECK(wm_drag_update(&g, (WmVec3){0, 0, 0}, (WmVec3){tgt.x / len, tgt.y / len, tgt.z / len}, &dx, &dy));
    NEAR(dx, a, 1e-4f); NEAR(dy, 0.5f, 1e-4f);
    /* walk all the way round to the left: yaw keeps growing past pi */
    for (int deg = 40; deg <= 200; deg += 20) {
        a = deg * 3.14159265f / 180.f;
        CHECK(wm_drag_update(&g, (WmVec3){0, 0, 0}, (WmVec3){-sinf(a), 0, -cosf(a)}, &dx, &dy));
    }
    NEAR(dx, 200.f * 3.14159265f / 180.f, 1e-3f);
    /* straight up never meets the cylinder: drag aborts */
    CHECK(!wm_drag_update(&g, (WmVec3){0, 0, 0}, (WmVec3){0, 1, 0}, &dx, &dy));
    CHECK(!g.active);
    /* from outside a cylinder pointing away: no grab */
    CHECK(!wm_drag_begin(&g, WM_DRAG_CYLINDER, frame, 2.f, (WmVec3){0, 0, -5}, (WmVec3){0, 0, -1}));

    /* plane at y 0 from 1.6 m up: 45 deg down hits 1.6 m ahead */
    CHECK(wm_drag_begin(&g, WM_DRAG_PLANE, frame, 0.f, (WmVec3){0, 1.6f, 0}, (WmVec3){0, -0.70710678f, -0.70710678f}));
    CHECK(wm_drag_update(&g, (WmVec3){1, 1.6f, 0}, (WmVec3){0, -0.70710678f, -0.70710678f}, &dx, &dy));
    NEAR(dx, 1.f, 1e-4f); NEAR(dy, 0.f, 1e-4f);

    WmDropTracker t = {-1};
    WmDropChange c = wm_drop_update(&t, 3);
    CHECK(c.exited == -1 && c.entered == 3);
    c = wm_drop_update(&t, 3);
    CHECK(c.exited == -1 && c.entered == -1);
    c = wm_drop_update(&t, 5);
    CHECK(c.exited == 3 && c.entered == 5);
    c = wm_drop_update(&t, -1);
    CHECK(c.exited == 5 && c.entered == -1);
}

static void control_bar(void) {
    WmDensity d = wm_density(NULL, NULL, false, 0, 0);
    float pa = 2 * 3.14159265f / (16 * 360);
    /* a 1024 px landscape cylinder host: 1024 px strip */
    CHECK(wm_control_bar_width(&d, WM_SHAPE_CYL_LANDSCAPE, 1024 * pa, 1.f, 1.f) == 1024);
    /* flat host 1.117 m at r 1: 1024 px; at layer scale 2, 512 */
    CHECK(wm_control_bar_width(&d, WM_SHAPE_FLAT, 1.1170107f, 1.f, 1.f) == 1024);
    CHECK(wm_control_bar_width(&d, WM_SHAPE_FLAT, 1.1170107f, 2.f, 1.f) == 512);
    CHECK(wm_control_bar_width(&d, WM_SHAPE_CYL_LANDSCAPE, 99 * pa, 1.f, 1.f) == 0);
    CHECK(wm_control_bar_width(&d, WM_SHAPE_CYL_LANDSCAPE, 100 * pa, 1.f, 1.f) == 100);
    CHECK(wm_control_bar_width(&d, WM_SHAPE_CYL_PORTRAIT, 1024 * pa, 1.f, 1.f) == 0);
    CHECK(wm_dp_to_px(&d, WM_CONTROL_BAR_H_DP) == 40);
    float x, w;
    wm_control_bar_crop(0, 10, 2, 9, &x, &w);
    NEAR(x, 0.2f, 1e-6f); NEAR(w, 0.7f, 1e-6f);
    wm_control_bar_crop(0, 10, -1, 11, &x, &w);
    NEAR(x, 0, 0); NEAR(w, 1, 0);
}

static int released[16], nrel;
static bool fence_done(uintptr_t f, void *u) { (void)u; return f >= 100; }
static void rel(int id, void *u) { (void)u; released[nrel++] = id; }

static void layers(void) {
    WmLayerList l;
    wm_layers_clear(&l);
    wm_layers_add(&l, WM_SLOT_TOP, 9);
    wm_layers_add(&l, WM_SLOT_PANELS, 3);
    wm_layers_add(&l, WM_SLOT_ENVIRONMENT, 1);
    wm_layers_add(&l, WM_SLOT_PANELS, 4);
    wm_layers_add(&l, WM_SLOT_GUARDIAN_BACK, 0);
    wm_layers_add(&l, WM_SLOT_GUARDIAN_FRONT, 8);
    int o[8];
    int n = wm_layers_order(&l, o, 8);
    CHECK(n == 6 && o[0] == 0 && o[1] == 1 && o[2] == 3 && o[3] == 4 && o[4] == 8 && o[5] == 9);
    CHECK(!wm_layers_add(&l, WM_SLOT_COUNT, 1));

    WmFrameState s = WM_FRAME_UNINIT;
    CHECK(!wm_frame_end(&s));
    CHECK(wm_frame_begin(&s));
    CHECK(!wm_frame_begin(&s));
    CHECK(wm_frame_end(&s));
    CHECK(wm_frame_begin(&s));

    WmRetire r;
    memset(&r, 0, sizeof r);
    int a[2] = {1, 2}, b[1] = {3}, c[1] = {4};
    /* frame A behind a busy fence (5), frame B behind a busy fence (6) */
    wm_retire_poll(&r, fence_done, NULL, rel, NULL);
    CHECK(wm_retire_push(&r, 5, a, 2));
    wm_retire_poll(&r, fence_done, NULL, rel, NULL);
    CHECK(nrel == 0);                       /* one busy frame: kept */
    CHECK(wm_retire_push(&r, 6, b, 1));
    wm_retire_poll(&r, fence_done, NULL, rel, NULL);
    /* two busy: the oldest (A) is freed anyway, B kept */
    CHECK(nrel == 2 && released[0] == 2 && released[1] == 1);
    CHECK(wm_retire_push(&r, 100, c, 1));
    r.q[(r.start) % 2].fence = 101;         /* B's fence now signalled */
    wm_retire_poll(&r, fence_done, NULL, rel, NULL);
    CHECK(nrel == 4 && released[2] == 3 && released[3] == 4);
    CHECK(r.start == r.end);
}

static void desktop(void) {
    WmDesktop d;
    CHECK(!wm_desktop_init(&d, WM_DESKTOP_COOPERATIVE, 2));
    CHECK(wm_desktop_init(&d, WM_DESKTOP_COOPERATIVE, 3));
    CHECK(d.defaultMonitor == 1);
    CHECK(wm_desktop_allows(WM_DESKTOP_EXCLUSIVE, WM_COOP_IMMERSIVE));
    CHECK(wm_desktop_allows(WM_DESKTOP_TABLET, WM_COOP_IMMERSIVE));
    CHECK(!wm_desktop_allows(WM_DESKTOP_COOPERATIVE, WM_COOP_IMMERSIVE));
    CHECK(!wm_desktop_allows(WM_DESKTOP_INVALID, WM_COOP_COOPERATIVE));

    /* default goes to the centre */
    CHECK(wm_desktop_target(&d, 10, -1, WM_TARGET_DEFAULT, -1) == 1);
    int drop;
    CHECK(wm_desktop_foreground(&d, 1, 10, &drop) && drop == WM_NO_PANEL);
    /* other from the centre: the right; from the right (last): the centre */
    CHECK(wm_desktop_target(&d, 11, -1, WM_TARGET_OTHER, 10) == 2);
    CHECK(wm_desktop_foreground(&d, 2, 11, NULL));
    CHECK(wm_desktop_target(&d, 12, -1, WM_TARGET_OTHER, 11) == 1);
    CHECK(wm_desktop_foreground(&d, 0, 13, NULL));
    CHECK(wm_desktop_target(&d, 12, -1, WM_TARGET_OTHER, 13) == 1);
    CHECK(wm_desktop_target(&d, 12, -1, WM_TARGET_SELF, 11) == 2);
    CHECK(wm_desktop_target(&d, 12, 0, WM_TARGET_SELF, 11) == 0);      /* explicit wins */
    CHECK(wm_desktop_target(&d, 12, -1, WM_TARGET_SELF, 99) == -1);    /* unknown source */
    CHECK(wm_desktop_target(&d, 11, 0, WM_TARGET_DEFAULT, -1) == 2);   /* already placed */

    /* foreground over 10 pushes it to the centre's background */
    CHECK(wm_desktop_foreground(&d, 1, 12, NULL));
    CHECK(d.m[1].fg == 12 && d.m[1].bgCount == 1 && d.m[1].bg[0] == 10);
    CHECK(wm_desktop_find(&d, 10) == 1);
    CHECK(wm_desktop_swap(&d, 0, 2) && d.m[0].fg == 11 && d.m[2].fg == 13);
    CHECK(wm_desktop_background(&d, 13) && d.m[2].fg == WM_NO_PANEL);
    CHECK(!wm_desktop_swap(&d, 0, 2));                                 /* empty monitor */
    CHECK(wm_desktop_move(&d, 11, 2) && d.m[2].fg == 11 && d.m[0].fg == WM_NO_PANEL);
    CHECK(wm_desktop_move(&d, 12, 2) && d.m[2].fg == 12 && d.m[1].fg == 11); /* swapped back */
    CHECK(wm_desktop_remove(&d, 10) && wm_desktop_find(&d, 10) == -1);

    /* the background list keeps 8; the oldest falls off */
    CHECK(wm_desktop_init(&d, WM_DESKTOP_EXCLUSIVE, 1));
    for (int i = 0; i < 10; i++) wm_desktop_foreground(&d, 0, 100 + i, &drop);
    CHECK(d.m[0].fg == 109 && d.m[0].bgCount == 8 && d.m[0].bg[0] == 108 && drop == 100);
    CHECK(!wm_desktop_move(&d, 109, 0) || d.type == WM_DESKTOP_COOPERATIVE);
    CHECK(wm_desktop_target(&d, 1, -1, WM_TARGET_OTHER, 109) == 0);    /* not cooperative */
}

static void devices(void) {
    WmDevices d;
    wm_devices_init(&d);
    CHECK(wm_devices_add(&d, 5, WM_DEV_CONTROLLER));
    CHECK(wm_devices_add(&d, 7, WM_DEV_CONTROLLER));
    CHECK(!wm_devices_add(&d, 5, WM_DEV_HAND));                       /* duplicate */
    CHECK(wm_devices_set_primary(&d, 7, WM_DEVICE_AUTO));
    CHECK(d.primary == 7 && d.secondary == 5 && d.previousPrimary == WM_DEVICE_NONE);
    CHECK(!wm_devices_set_primary(&d, 7, WM_DEVICE_AUTO));            /* same: no switch */
    CHECK(wm_devices_set_primary(&d, 5, 9) && d.secondary == WM_DEVICE_NONE); /* unknown sec */
    CHECK(d.previousPrimary == 7 && d.switches == 2);
    CHECK(wm_devices_set_primary(&d, 42, WM_DEVICE_AUTO));             /* unknown: cleared */
    CHECK(d.primary == WM_DEVICE_NONE && d.secondary == WM_DEVICE_NONE);
    wm_devices_set_primary(&d, 5, 7);
    wm_devices_remove(&d, 7);                                          /* secondary gone */
    CHECK(d.primary == 5 && d.secondary == WM_DEVICE_NONE);
    wm_devices_set_primary(&d, 5, WM_DEVICE_AUTO);
    CHECK(d.secondary == WM_DEVICE_NONE);                              /* nobody else */
    wm_devices_add(&d, 8, WM_DEV_HAND);
    wm_devices_set_primary(&d, 5, WM_DEVICE_AUTO);
    wm_devices_remove(&d, 5);                                          /* primary gone */
    CHECK(d.primary == WM_DEVICE_NONE && d.secondary == WM_DEVICE_NONE && d.count == 1);

    CHECK(!wm_route_use_secondary(true, false, true, false));
    CHECK(!wm_route_use_secondary(false, true, true, false));
    CHECK(wm_route_use_secondary(false, false, false, true));
    CHECK(!wm_route_use_secondary(false, false, false, false));

    /* keyboard box 40 x 2 x 14 cm at the origin, no rotation */
    WmVec3 mn = {-0.2f, -0.01f, -0.07f}, mx = {0.2f, 0.01f, 0.07f};
    NEAR(wm_keyboard_hand_distance(ID, mn, mx, (WmVec3){0, 0, 0}), 0, 0);
    /* 10 cm above: y half 0.01 + pad 0.01 -> 0.08 out */
    NEAR(wm_keyboard_hand_distance(ID, mn, mx, (WmVec3){0, 0.1f, 0}), 0.08f, 1e-5f);
    /* x 0.3 -> 0.1 out; the -2.5 cm z shift keeps z inside */
    NEAR(wm_keyboard_hand_distance(ID, mn, mx, (WmVec3){0.3f, 0, 0}), 0.1f, 1e-5f);
    /* z 0.1 -> shifted 0.075 -> 0.005 out; z -0.1 -> -0.125 -> 0.055 out */
    NEAR(wm_keyboard_hand_distance(ID, mn, mx, (WmVec3){0, 0, 0.1f}), 0.005f, 1e-5f);
    NEAR(wm_keyboard_hand_distance(ID, mn, mx, (WmVec3){0, 0, -0.1f}), 0.055f, 1e-5f);
    /* keyboard moved 1 m right: the same point measures from it */
    WmPose kb = {{0, 0, 0, 1}, {1, 0, 0}};
    NEAR(wm_keyboard_hand_distance(kb, mn, mx, (WmVec3){1, 0.1f, 0}), 0.08f, 1e-5f);

    WmHandFade f = wm_hand_fade(0.01f);
    NEAR(f.handAlpha, 0, 0); NEAR(f.passthroughAlpha, 1, 0);
    f = wm_hand_fade(0.0425f);                                         /* half way */
    NEAR(f.handAlpha, 0.5f, 1e-5f); NEAR(f.passthroughAlpha, 0.5f, 1e-5f);
    f = wm_hand_fade(0.06f);
    NEAR(f.handAlpha, 1, 0); NEAR(f.passthroughAlpha, 0, 0);
}

static void proximity(void) {
    WmDensity d = wm_density(NULL, NULL, false, 0, 0);
    WmPresentation p;
    float dist;
    WmVec3 n;
    /* flat panel 2 m ahead, facing the user (pose at z -2, no rotation) */
    WmPose at = {{0, 0, 0, 1}, {0, 0, -2}};
    CHECK(wm_present(&d, WM_SHAPE_FLAT, 1000, 500, 2.f, 1.f, FULL, at, &p));
    CHECK(wm_panel_distance(&p, (WmVec3){0.1f, 0, -1.95f}, &dist, &n));
    NEAR(dist, 0.05f, 1e-5f); NEAR(n.z, 1, 1e-6f);                    /* 5 cm in front */
    CHECK(wm_panel_distance(&p, (WmVec3){0, 0, -2.03f}, &dist, &n));
    NEAR(dist, -0.03f, 1e-5f); NEAR(n.z, 1, 1e-6f);                   /* 3 cm behind */
    /* same panel turned 90 degrees left (yaw +90): its front faces +X */
    float s = sqrtf(0.5f);
    WmPose turned = {{0, s, 0, s}, {0, 0, -2}};
    CHECK(wm_present(&d, WM_SHAPE_FLAT, 1000, 500, 2.f, 1.f, FULL, turned, &p));
    CHECK(wm_panel_distance(&p, (WmVec3){0.1f, 0, -2}, &dist, &n));
    NEAR(dist, 0.1f, 1e-5f); NEAR(n.x, 1, 1e-5f);
    /* cylinder r 1.5 around the user: 1.4 m out = 0.1 inside, normal to the axis */
    CHECK(wm_present(&d, WM_SHAPE_CYL_LANDSCAPE, 1024, 512, 1.5f, 1.f, FULL, ID, &p));
    CHECK(wm_panel_distance(&p, (WmVec3){0, 0.2f, -1.4f}, &dist, &n));
    NEAR(dist, 0.1f, 1e-5f); NEAR(n.z, 1, 1e-5f); NEAR(n.y, 0, 0);
    CHECK(wm_panel_distance(&p, (WmVec3){1.6f, 0, 0}, &dist, &n));
    NEAR(dist, -0.1f, 1e-5f); NEAR(n.x, -1, 1e-5f);                   /* outside */
    CHECK(wm_panel_distance(&p, (WmVec3){0, 0, 0}, &dist, &n));
    NEAR(dist, 1.5f, 1e-5f); NEAR(n.x, 1, 0);                         /* on the axis */
    /* equirect 360/180 panels present as flat (same size as a flat one) */
    WmPresentation f;
    CHECK(wm_present(&d, WM_SHAPE_FLAT, 1000, 500, 2.f, 1.f, FULL, at, &f));
    CHECK(wm_present(&d, WM_SHAPE_EQUIRECT_360, 1000, 500, 2.f, 1.f, FULL, at, &p));
    CHECK(p.shape == WM_SHAPE_FLAT); NEAR(p.widthM, f.widthM, 0); NEAR(p.heightM, f.heightM, 0);
    CHECK(wm_present(&d, WM_SHAPE_EQUIRECT_180, 1000, 500, 2.f, 1.f, FULL, at, &p));
    CHECK(p.shape == WM_SHAPE_FLAT);
    CHECK(!wm_present(&d, (WmShape)5, 1000, 500, 2.f, 1.f, FULL, at, &p)); /* unknown */
}

static void button_map(void) {
    WmButtonOverride ok[] = {{0, 5}, {1, 6}};
    WmButtonCombo combo[] = {{(1u << 2) | (1u << 3), 7}};
    CHECK(wm_button_map_check(ok, 2, combo, 1) == WM_MAP_OK);
    CHECK(wm_button_map_check(NULL, 0, NULL, 0) == WM_MAP_OK);
    WmButtonOverride dup[] = {{0, 5}, {0, 6}};
    CHECK(wm_button_map_check(dup, 2, NULL, 0) == WM_MAP_OVERRIDE_DUPLICATE);
    WmButtonOverride chain[] = {{0, 1}, {1, 2}};                  /* 0->1 but 1 is overridden */
    CHECK(wm_button_map_check(chain, 2, NULL, 0) == WM_MAP_OVERRIDE_TO_OVERRIDDEN);
    WmButtonOverride self[] = {{4, 4}};
    CHECK(wm_button_map_check(self, 1, NULL, 0) == WM_MAP_OVERRIDE_TO_OVERRIDDEN);
    WmButtonOverride intoCombo[] = {{0, 2}};                      /* 2 feeds the combo */
    CHECK(wm_button_map_check(intoCombo, 1, combo, 1) == WM_MAP_OVERRIDE_TO_COMBO_SOURCE);
    WmButtonCombo one[] = {{1u << 2, 7}};
    CHECK(wm_button_map_check(NULL, 0, one, 1) == WM_MAP_COMBO_TOO_FEW);
    WmButtonCombo twice[] = {{(1u << 2) | (1u << 3), 7}, {(1u << 3) | (1u << 2), 8}};
    CHECK(wm_button_map_check(NULL, 0, twice, 2) == WM_MAP_COMBO_DUPLICATE);
    WmButtonCombo toOv[] = {{(1u << 2) | (1u << 3), 0}};          /* 0 is overridden */
    CHECK(wm_button_map_check(ok, 2, toOv, 1) == WM_MAP_COMBO_TO_OVERRIDDEN);
    WmButtonOverride bad[] = {{40, 1}};
    CHECK(wm_button_map_check(bad, 1, NULL, 0) == WM_MAP_BAD_BUTTON);
}

static void uv_world(void) {
    WmDensity d = wm_density(NULL, NULL, false, 0, 0);
    WmPresentation p;
    WmVec3 w;
    WmPose at = {{0, 0, 0, 1}, {0, 1.5f, -2}};
    CHECK(wm_present(&d, WM_SHAPE_FLAT, 1024, 640, 2.f, 1.f, FULL, at, &p));
    CHECK(wm_uv_to_world(&p, 0.5f, 0.f, &w));                     /* top centre */
    NEAR(w.x, 0, 1e-6f); NEAR(w.y, 1.5f + p.heightM / 2, 1e-5f); NEAR(w.z, -2, 1e-6f);
    CHECK(wm_uv_to_world(&p, 1.f, 1.f, &w));                      /* bottom right */
    NEAR(w.x, p.widthM / 2, 1e-5f); NEAR(w.y, 1.5f - p.heightM / 2, 1e-5f);
    /* cylinder: the arc's right end is half the central angle round */
    CHECK(wm_present(&d, WM_SHAPE_CYL_LANDSCAPE, 1024, 512, 1.5f, 1.f, FULL, ID, &p));
    CHECK(wm_uv_to_world(&p, 1.f, 0.5f, &w));
    float half = p.centralAngle / 2;
    NEAR(w.x, 1.5f * sinf(half), 1e-5f); NEAR(w.z, -1.5f * cosf(half), 1e-5f); NEAR(w.y, 0, 1e-6f);
    /* round trip through the hit test, landscape and portrait */
    float u, v;
    CHECK(wm_uv_to_world(&p, 0.3f, 0.7f, &w));
    CHECK(wm_hit(&p, (WmVec3){0, 0, 0}, w, 5, &u, &v, NULL));      /* dir = w from origin */
    NEAR(u, 0.3f, 1e-4f); NEAR(v, 0.7f, 1e-4f);
    CHECK(wm_present(&d, WM_SHAPE_CYL_PORTRAIT, 512, 1024, 1.5f, 1.f, FULL, ID, &p));
    CHECK(wm_uv_to_world(&p, 0.3f, 0.7f, &w));
    CHECK(wm_hit(&p, (WmVec3){0, 0, 0}, w, 5, &u, &v, NULL));
    NEAR(u, 0.3f, 1e-4f); NEAR(v, 0.7f, 1e-4f);
}

static void drag_item(void) {
    WmVec3 up = {0, 1, 0};
    /* looking straight ahead at a wall 2 m away: item 0.1 m in front, no turn */
    WmPose p = wm_drag_item_pose((WmVec3){0, 1, -2}, (WmVec3){0, 0, -1}, up, 0.1f);
    NEAR(p.p.z, -1.9f, 1e-6f); NEAR(p.p.y, 1, 0);
    NEAR(p.q.w, 1, 1e-6f); NEAR(p.q.y, 0, 1e-6f);
    /* pointing right (+X): item turned -90 degrees about Y so +Z faces back (-X) */
    p = wm_drag_item_pose((WmVec3){2, 1, 0}, (WmVec3){1, 0, 0}, up, 0.1f);
    NEAR(p.p.x, 1.9f, 1e-6f);
    NEAR(p.q.y, -sqrtf(0.5f), 1e-5f); NEAR(p.q.w, sqrtf(0.5f), 1e-5f);
    WmVec3 z = wm_qrot(p.q, (WmVec3){0, 0, 1});
    NEAR(z.x, -1, 1e-5f);
    /* straight down along up: rotation left alone */
    p = wm_drag_item_pose((WmVec3){0, 0, 0}, (WmVec3){0, -1, 0}, up, 0.25f);
    NEAR(p.q.w, 1, 0); NEAR(p.p.y, 0.25f, 1e-6f);
}

static void far_field(void) {
    WmVec3 pos, n;
    /* straight ahead from eye height to a 10 m far field */
    CHECK(wm_drag_far_field((WmVec3){0, 1.5f, 0}, (WmVec3){0, 0, -1}, 10, &pos, &n));
    NEAR(pos.z, -10, 1e-5f); NEAR(pos.y, 1.5f, 0); NEAR(n.z, -1, 1e-6f);
    /* pointing down 45 degrees: the cylinder point would be under the floor
     * (1.5 - 10 = -8.5), so it slides back along the ray to 0.1 m high */
    float s = sqrtf(0.5f);
    CHECK(wm_drag_far_field((WmVec3){0, 1.5f, 0}, (WmVec3){0, -s, -s}, 10, &pos, &n));
    NEAR(pos.y, 0.1f, 1e-6f); NEAR(pos.z, -1.4f, 1e-4f); NEAR(n.z, -1, 1e-6f);
    CHECK(!wm_drag_far_field((WmVec3){0, 1, 0}, (WmVec3){0, 1, 0}, 10, &pos, &n)); /* straight up */
    CHECK(!wm_drag_far_field((WmVec3){20, 1, 0}, (WmVec3){-1, 0, 0}, 10, &pos, &n)); /* outside */
}

static void empty_monitor(void) {
    WmDensity d = wm_density(NULL, NULL, false, 0, 0);   /* 16 px/deg */
    WmBounds b = wm_empty_monitor_bounds(&d, 1.f, false);
    /* 800 dp at 16 px/deg = 50 degrees wide; 500 dp at r 1 m = 0.5454 m tall */
    NEAR(b.yawMax, 25.f * 3.14159265f / 180.f, 1e-5f); NEAR(b.yawMin, -b.yawMax, 0);
    NEAR(b.yMax, 250.f * 2.f * 3.14159265f / (16.f * 360.f), 1e-5f); NEAR(b.yMin, -b.yMax, 0);
    WmBounds c = wm_empty_monitor_bounds(&d, 1.f, true);
    NEAR(c.yMax, b.yMax, 0);
    NEAR(c.yMin, b.yMin - 40.f * 2.f * 3.14159265f / (16.f * 360.f), 1e-5f); /* bar strip */
}

static void activate(void) {
    bool lim;
    CHECK(wm_activate_choice(0, false, false, &lim) == WM_ACTIVATE_LAUNCH_NEW && !lim);
    CHECK(wm_activate_choice(1, false, false, &lim) == WM_ACTIVATE_RESTORE && !lim);
    CHECK(wm_activate_choice(1, true, true, &lim) == WM_ACTIVATE_RESTORE && !lim);
    CHECK(wm_activate_choice(2, false, true, &lim) == WM_ACTIVATE_LAUNCH_NEW && !lim);
    CHECK(wm_activate_choice(3, false, true, &lim) == WM_ACTIVATE_RESTORE && lim);
}

static void haptics(void) {
    unsigned char clip[3] = {0, 51, 255};
    float a[3];
    CHECK(wm_haptic_envelope(clip, 3, a) == 6000000LL);   /* 3 samples x 2 ms */
    NEAR(a[0], 0, 0); NEAR(a[1], 0.2f, 1e-6f); NEAR(a[2], 1, 0);
    CHECK(wm_haptic_envelope(clip, 0, a) == 0);
}

static void handle_hit(void) {
    WmDensity d = wm_density(NULL, NULL, false, 0, 0);
    WmPresentation p;
    WmPose at = {{0, 0, 0, 1}, {0, 0, -2}};
    CHECK(wm_present(&d, WM_SHAPE_FLAT, 400, 100, 2.f, 1.f, FULL, at, &p));
    float u, v;
    /* from the front: both hit */
    CHECK(wm_hit(&p, (WmVec3){0, 0, 0}, (WmVec3){0, 0, -1}, 5, &u, &v, NULL));
    CHECK(wm_hit_handle(&p, (WmVec3){0, 0, 0}, (WmVec3){0, 0, -1}, 5, &u, &v, NULL));
    NEAR(u, 0.5f, 1e-5f);
    /* from behind: a panel is hit, a handle is not */
    CHECK(wm_hit(&p, (WmVec3){0, 0, -4}, (WmVec3){0, 0, 1}, 5, &u, &v, NULL));
    CHECK(!wm_hit_handle(&p, (WmVec3){0, 0, -4}, (WmVec3){0, 0, 1}, 5, &u, &v, NULL));
}


static void crop_and_layer_kind(void) {
    /* a panel showing its middle half */
    WmCrop c = {0.25f, 0.25f, 0.5f, 0.5f};
    CHECK(wm_uv_in_crop(0.5f, 0.5f, c));
    CHECK(wm_uv_in_crop(0.25f, 0.75f, c));          /* edges count */
    CHECK(!wm_uv_in_crop(0.2f, 0.5f, c));
    CHECK(!wm_uv_in_crop(0.5f, 0.8f, c));
    CHECK(!wm_uv_in_crop(1.1f, 0.5f, (WmCrop){0, 0, 2, 1}));  /* outside 0..1 */
    float u = 0.9f, v = -0.1f;
    wm_uv_clamp_crop(c, &u, &v);
    NEAR(u, 0.75f, 1e-6f); NEAR(v, 0.25f, 1e-6f);
    u = 0.4f; v = 0.6f;
    wm_uv_clamp_crop(c, &u, &v);                     /* inside: unchanged */
    NEAR(u, 0.4f, 1e-6f); NEAR(v, 0.6f, 1e-6f);

    CHECK(wm_layer_kind(WM_SHAPE_FLAT) == WM_LAYER_QUAD);
    CHECK(wm_layer_kind(WM_SHAPE_CYL_PORTRAIT) == WM_LAYER_CYLINDER);
    CHECK(wm_layer_kind(WM_SHAPE_EQUIRECT_180) == WM_LAYER_EQUIRECT);
    CHECK(wm_layer_kind(WM_SHAPE_SCREEN) == WM_LAYER_SCREEN);
    CHECK(wm_layer_kind(WM_SHAPE_HIDDEN) == WM_LAYER_NONE);

    CHECK(wm_layer_quality_flags(0, 0) == 0);
    CHECK(wm_layer_quality_flags(2, 1) == (2 | 4));
    CHECK(wm_layer_quality_flags(1, 2) == (1 | 8));
    CHECK(wm_layer_quality_flags(3, 0) == -1);

    CHECK(wm_equirect_mapping(12, 0) == 1);
    CHECK(wm_equirect_mapping(12, 1) == 3);
    CHECK(wm_equirect_mapping(13, 2) == 5);
    CHECK(wm_equirect_mapping(1, 0) == 0);
    CHECK(wm_equirect_mapping(13, 3) == 0);

    /* a 4:3 picture in a 16:9 area gets bars left and right */
    WmCrop full = {0, 0, 1, 1};
    WmCrop f = wm_tex_fit(1, full, 4.f / 3.f, 16.f / 9.f);
    NEAR(f.w, 0.75f, 1e-5f); NEAR(f.x, 0.125f, 1e-5f);
    NEAR(f.y, 0.f, 1e-6f); NEAR(f.h, 1.f, 1e-6f);
    /* a 2:1 picture in a 1:1 area gets bars top and bottom */
    f = wm_tex_fit(1, full, 2.f, 1.f);
    NEAR(f.h, 0.5f, 1e-5f); NEAR(f.y, 0.25f, 1e-5f);
    /* stretch keeps the area */
    f = wm_tex_fit(0, (WmCrop){0.1f, 0.2f, 0.5f, 0.5f}, 2.f, 1.f);
    NEAR(f.x, 0.1f, 1e-6f); NEAR(f.w, 0.5f, 1e-6f);
}


static void rounded_outline(void) {
    CHECK(wm_corner_segments(0.f) == 1);
    CHECK(wm_corner_segments(24.f) == 10);           /* 24 * 0.417 = 10.008 */
    float xy[512];
    /* 1000 x 500 panel, 50 px corners: 20 segments, 21 points a corner */
    int n = wm_rounded_outline(WM_ROUND_ALL, 1000, 500, 50, xy, 256);
    CHECK(n == 4 * 21);
    /* first point: left edge, 50 px above the bottom */
    NEAR(xy[0], -1.f, 1e-5f); NEAR(xy[1], -1.f + 2.f * 50.f / 500.f, 1e-5f);
    /* end of the first arc: bottom edge, 50 px from the left */
    NEAR(xy[2 * 20], -1.f + 2.f * 50.f / 1000.f, 1e-5f); NEAR(xy[2 * 20 + 1], -1.f, 1e-5f);
    /* middle of the bottom-left arc is 50 px from its centre, on the diagonal */
    {
        float px = (xy[2 * 10] + 1.f) * 500.f, py = (xy[2 * 10 + 1] + 1.f) * 250.f;
        NEAR(sqrtf((px - 50.f) * (px - 50.f) + (py - 50.f) * (py - 50.f)), 50.f, 0.05f);
        NEAR(px, py, 0.05f);
    }
    for (int i = 0; i < n * 2; i++) CHECK(xy[i] >= -1.00001f && xy[i] <= 1.00001f);
    /* counter-clockwise: positive signed area */
    {
        float area = 0;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            area += xy[2 * i] * xy[2 * j + 1] - xy[2 * j] * xy[2 * i + 1];
        }
        CHECK(area > 0.f);
        CHECK(area * 0.5f < 4.f);                    /* corners cut away */
    }
    /* left pair only: the right corners stay square */
    n = wm_rounded_outline(WM_ROUND_LEFT, 1000, 500, 50, xy, 256);
    CHECK(n == 2 * 21 + 2);
    NEAR(xy[2 * 21], 1.f, 1e-6f); NEAR(xy[2 * 21 + 1], -1.f, 1e-6f);     /* BR */
    NEAR(xy[2 * 22], 1.f, 1e-6f); NEAR(xy[2 * 22 + 1], 1.f, 1e-6f);      /* TR */
    /* top pair: bottom corners are the first two points */
    n = wm_rounded_outline(WM_ROUND_TOP, 1000, 500, 50, xy, 256);
    CHECK(n == 2 + 2 * 21);
    NEAR(xy[0], -1.f, 1e-6f); NEAR(xy[1], -1.f, 1e-6f);
    NEAR(xy[2], 1.f, 1e-6f); NEAR(xy[3], -1.f, 1e-6f);
    /* no radius or one too big: plain quad */
    CHECK(wm_rounded_outline(WM_ROUND_ALL, 1000, 500, 0, xy, 256) == 4);
    CHECK(wm_rounded_outline(WM_ROUND_ALL, 1000, 500, 300, xy, 256) == 4);   /* 300 > 250 */
    CHECK(wm_rounded_outline(WM_ROUND_TOP, 1000, 500, 300, xy, 512) > 4);    /* top pair may */
    /* not enough room */
    CHECK(wm_rounded_outline(WM_ROUND_ALL, 1000, 500, 50, xy, 10) == 0);

    /* curved quad strips: 300 px, square ends -> 300/13 = 23, less one */
    bool bad;
    CHECK(wm_curved_quad_strips(300, 20, 4, false, false, &bad) == 22 && !bad);
    /* rounded both ends: middle 260 -> 19, plus 4 + 4 */
    CHECK(wm_curved_quad_strips(300, 20, 4, true, true, &bad) == 27 && !bad);
    /* tiny quad: middle strips never negative */
    CHECK(wm_curved_quad_strips(10, 0, 4, false, false, &bad) == 0 && !bad);
    /* corners longer than the quad: flagged, still drawn with corner strips */
    CHECK(wm_curved_quad_strips(30, 20, 4, true, true, &bad) == 8 && bad);
}


static void uv_normal(void) {
    WmDensity d = wm_density(NULL, NULL, false, 0, 0);
    WmPresentation p;
    WmPose at = {{0, 0, 0, 1}, {0, 0, 0}};
    CHECK(wm_present(&d, WM_SHAPE_CYL_LANDSCAPE, 1600, 800, 2.f, 1.f, FULL, at, &p));
    /* at any u the normal points from the surface back to the axis */
    for (int i = 0; i <= 4; i++) {
        float u = i / 4.f;
        WmVec3 w, n;
        CHECK(wm_uv_to_world(&p, u, 0.5f, &w));
        CHECK(wm_uv_normal(&p, u, 0.5f, &n));
        WmVec3 back = {w.x + n.x * 2.f, w.y, w.z + n.z * 2.f};   /* radius 2 */
        NEAR(back.x, 0.f, 1e-4f); NEAR(back.z, 0.f, 1e-4f);
        NEAR(n.y, 0.f, 1e-6f);
    }
    /* flat, turned to face +X: normal is +X */
    float s = sinf(0.785398f);
    WmPose turned = {{0, s, 0, s}, {0, 0, 0}};
    CHECK(wm_present(&d, WM_SHAPE_FLAT, 400, 300, 2.f, 1.f, FULL, turned, &p));
    WmVec3 n;
    CHECK(wm_uv_normal(&p, 0.2f, 0.7f, &n));
    NEAR(n.x, 1.f, 1e-5f); NEAR(n.z, 0.f, 1e-5f);
    p.shape = WM_SHAPE_HIDDEN;
    CHECK(!wm_uv_normal(&p, 0.5f, 0.5f, &n));

    /* surface distance ignores the panel's edges */
    WmPose ahead = {{0, 0, 0, 1}, {0, 0, -2}};
    CHECK(wm_present(&d, WM_SHAPE_FLAT, 400, 300, 2.f, 1.f, FULL, ahead, &p));
    float dist;
    /* aimed 45 degrees off, far past the small panel: plane still hit at 2*sqrt(2) */
    CHECK(wm_ray_surface_distance(&p, (WmVec3){0, 0, 0}, (WmVec3){0.70710678f, 0, -0.70710678f}, &dist));
    NEAR(dist, 2.828427f, 1e-4f);
    CHECK(!wm_hit(&p, (WmVec3){0, 0, 0}, (WmVec3){0.70710678f, 0, -0.70710678f}, 10, NULL, NULL, NULL));
    /* from behind, toward it: hit; away from it: none */
    CHECK(wm_ray_surface_distance(&p, (WmVec3){0, 0, -3}, (WmVec3){0, 0, 1}, &dist));
    NEAR(dist, 1.f, 1e-5f);
    CHECK(!wm_ray_surface_distance(&p, (WmVec3){0, 0, 0}, (WmVec3){0, 0, 1}, &dist));
    /* cylinder radius 2 round the user: any direction meets it at 2 */
    CHECK(wm_present(&d, WM_SHAPE_CYL_LANDSCAPE, 400, 300, 2.f, 1.f, FULL, at, &p));
    CHECK(wm_ray_surface_distance(&p, (WmVec3){0, 0, 0}, (WmVec3){0, 0, 1}, &dist));
    NEAR(dist, 2.f, 1e-5f);
    CHECK(wm_ray_surface_distance(&p, (WmVec3){1, 0, 0}, (WmVec3){1, 0, 0}, &dist));
    NEAR(dist, 1.f, 1e-5f);
    /* straight up the axis never meets it */
    CHECK(!wm_ray_surface_distance(&p, (WmVec3){0, 0, 0}, (WmVec3){0, 1, 0}, &dist));
}


static void android_input(void) {
    CHECK(wm_android_device_active(100.0, 129.9));
    CHECK(wm_android_device_active(100.0, 130.0));
    CHECK(!wm_android_device_active(100.0, 130.1));
    CHECK(wm_android_key_held(true, 5.0, 50.0));      /* still down */
    CHECK(wm_android_key_held(false, 5.0, 5.3));      /* tap, within 0.4 s */
    CHECK(!wm_android_key_held(false, 5.0, 5.5));
}

int main(void) {
    android_input();
    uv_normal();
    rounded_outline();
    crop_and_layer_kind();
    handle_hit();
    haptics();
    activate();
    empty_monitor();
    far_field();
    drag_item();
    uv_world();
    button_map();
    proximity();
    devices();
    desktop();
    control_bar();
    layers();
    input();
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
