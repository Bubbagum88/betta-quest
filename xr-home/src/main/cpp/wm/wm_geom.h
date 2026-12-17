/*
 * Betta window manager: panel geometry, hit-testing, resizing and the
 * side-by-side desktop layout.
 *
 * Behaviour matches VrShell's native shell (libshell.so, VrShell
 * 455911078, firmware v50) as described in quest1-DECOMP specs 39 and 47
 * and the per-function notes in docs/vrshell-native-port.md. The code and
 * names are Betta's own. Pure C, no OpenXR or GL, so it runs in host tests
 * (xr-home/test/wm_test.c).
 *
 * Units, as in VrShell: a panel is sized in panel pixels. Width is an angle
 * around the user (pixels / ppd degrees, whatever the distance); height is
 * metres at the panel's radius. dp turn into pixels through layout scale.
 */
#ifndef BETTA_WM_GEOM_H
#define BETTA_WM_GEOM_H

#include <stdbool.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

/* ---- Pixel model ------------------------------------------------------ */

#define WM_PPD_DEFAULT          16    /* ro.ovr.displaydensity unset */
#define WM_PPD_OVERRIDE_MIN     13    /* debug override clamp */
#define WM_PPD_OVERRIDE_MAX     26
#define WM_LAYOUT_SCALE_DEFAULT 1.0f  /* ro.ovr.layoutscale unset */
#define WM_LAYOUT_SCALE_MIN     1.0f
#define WM_LAYOUT_SCALE_MAX     2.0f

typedef struct {
    float ppd;          /* panel pixels per degree of view */
    float layoutScale;  /* panel pixels per dp */
} WmDensity;

/* Density from the two system property strings (NULL or "" = unset). When
 * overrideOn, the override values are clamped as VrShell clamps them. */
WmDensity wm_density(const char *displayDensityProp, const char *layoutScaleProp,
                     bool overrideOn, int ppdOverride, float layoutScaleOverride);

int   wm_dp_to_px(const WmDensity *d, float dp);          /* round(scale*dp) */
float wm_px_angle(const WmDensity *d);                     /* radians per px */
float wm_px_metres(const WmDensity *d, float radius);      /* metres per px at radius */
float wm_metres_px(const WmDensity *d, float radius);      /* px per metre at radius */
/* A size in metres at a radius, as panel pixels (VrShell's RequestResize). */
int   wm_metres_to_px(const WmDensity *d, float radius, float layerScale, float metres);

/* ---- Shapes and presentation ----------------------------------------- */

/* Numbers are the socket `configure` shape numbers (spec 46). */
typedef enum {
    WM_SHAPE_HIDDEN = 0,
    WM_SHAPE_FLAT = 1,
    WM_SHAPE_CYL_LANDSCAPE = 2,
    WM_SHAPE_CYL_PORTRAIT = 3,
    /* Equirect panels (spec 46 configure shapes): drawn as equirect
     * layers, but sized, hit-tested and poked as flat panels, so their
     * presentation reports WM_SHAPE_FLAT, as VrShell's does. */
    WM_SHAPE_EQUIRECT_360 = 12,
    WM_SHAPE_EQUIRECT_180 = 13,
    WM_SHAPE_SCREEN = 14,
} WmShape;

typedef struct { float x, y, z; } WmVec3;
typedef struct { float x, y, z, w; } WmQuat;
typedef struct { WmQuat q; WmVec3 p; } WmPose;
/* Rotate a vector by a unit quaternion; world <-> pose-local points. */
WmVec3 wm_qrot(WmQuat q, WmVec3 v);
WmVec3 wm_to_local(const WmPose *p, WmVec3 world);
WmVec3 wm_to_world(const WmPose *p, WmVec3 local);

/* Part of the panel texture actually shown, 0..1 (VrShell's clipping rect). */
typedef struct { float x, y, w, h; } WmCrop;

typedef struct {
    WmShape shape;
    WmPose pose;        /* flat: centre of the quad. cylinder: centre of the
                           circle, -Z towards the arc's middle */
    float radius;       /* cylinder radius (metres); for flat, the
                           density radius used to size it */
    float widthM;       /* flat: quad width; cylinder: arc length */
    float heightM;
    float centralAngle; /* cylinder only: arc angle (radians) */
} WmPresentation;

/* Lays out a panel of wPx x hPx pixels. Returns false (and a hidden
 * presentation) for a zero-sized panel. Crop shrinks what is shown and
 * moves it so the shown part stays centred where the full panel was
 * (VrShell does the same); a crop wider than 1 is clamped. */
bool wm_present(const WmDensity *d, WmShape shape, int wPx, int hPx, float radius,
                float layerScale, WmCrop crop, WmPose pose, WmPresentation *out);

/* Ray against a presentation. Like VrShell this is a segment test: the
 * ray runs from `start` for `maxLen` metres. On a hit returns true with
 * (u, v) on the panel texture (u right, v down, 0..1) and the hit point.
 * Cylinders are hit from inside only (the user's side). */
bool wm_hit(const WmPresentation *pr, WmVec3 start, WmVec3 dir, float maxLen,
            float *u, float *v, WmVec3 *hit);

/* Hit test for a window's handles (drag bar, corner handles): as wm_hit,
 * but a flat handle is only hit from the front (ray going from +Z to -Z),
 * as VrShell's handle views do; cylinders are inside-out as before. */
bool wm_hit_handle(const WmPresentation *pr, WmVec3 start, WmVec3 dir, float maxLen,
                   float *u, float *v, WmVec3 *hit);

/* Whether a hit's texture coordinates (full panel, 0..1) fall on the
 * shown part of a cropped panel: inside 0..1 and inside the crop rectangle,
 * edges included. VrShell marks a panel hit "on content" this way. */
bool wm_uv_in_crop(float u, float v, WmCrop crop);

/* Clamps texture coordinates onto the crop rectangle, as VrShell does for
 * a ray that hits outside the shown part while a drag keeps the panel. */
void wm_uv_clamp_crop(WmCrop crop, float *u, float *v);

/* Where a surface's picture goes on its layer texture. `rect` is the
 * area given to it (texture units). Mode 0 stretches it over the rect;
 * mode 1 fits it inside, keeping `contentAspect` (w/h) against the rect's
 * `rectAspect`, centred with bars on the long side (VrShell's two modes for
 * a panel surface's texture matrix). Other modes leave the rect as is. */
WmCrop wm_tex_fit(int mode, WmCrop rect, float contentAspect, float rectAspect);

/* ---- Rounded panel outline -------------------------------------------- */

/* Which corners of a flat panel are rounded (VrShell's border radius
 * types): all four, the left pair, the right pair, the top pair or the
 * bottom pair. */
typedef enum {
    WM_ROUND_ALL = 0,
    WM_ROUND_LEFT = 1,
    WM_ROUND_RIGHT = 2,
    WM_ROUND_TOP = 3,
    WM_ROUND_BOTTOM = 4,
} WmRoundCorners;

/* Arc segments per rounded corner for a radius in panel pixels:
 * max(1, int(radius * 0.417)), as VrShell. */
int wm_corner_segments(float radiusPx);

/* Outline of a rounded flat panel of wPx x hPx with corner radius
 * radiusPx, as points (x, y) in the panel's -1..1 square (y up),
 * counter-clockwise from the bottom-left corner. A rounded corner is a
 * quarter ellipse of radius 2*radius/w by 2*radius/h (circular on the
 * panel), wm_corner_segments steps long; a square corner is one point.
 * Texture coordinates follow as u = (x+1)/2, v = (1-y)/2.
 * A radius of 0 or less gives the plain quad (4 points). So does a radius
 * too big for the shape: more than half the side a rounded pair shares
 * (VrShell logs "invalid border radius" and draws a quad; its own per-type
 * limit table was not read, these are the limits where corners would
 * overlap). Returns the point count, or 0 if `max` is too small. */
int wm_rounded_outline(WmRoundCorners corners, float wPx, float hPx, float radiusPx,
                       float *xy, int max);

/* A flat UI quad drawn on a cylinder panel bends with it, cut into strips
 * across the curve. `lengthPx` is the quad's length along the curve in
 * panel pixels; a rounded end takes `radiusPx` of it and adds
 * `cornerSegs` strips. The straight middle gets one strip per 13 px, less
 * one (at least 0), as VrShell. Returns the strip count (vertex count is
 * 2 * strips + 4); *invalid is set when the corners need more length than
 * the quad has (VrShell logs it and still draws). */
int wm_curved_quad_strips(float lengthPx, float radiusPx, int cornerSegs, bool roundedStart,
                          bool roundedEnd, bool *invalid);

/* ---- Resizing --------------------------------------------------------- */

#define WM_RESIZE_MIN_W   320
#define WM_RESIZE_MAX_W   1600
#define WM_RESIZE_MIN_H   500
#define WM_RESIZE_MAX_H   960
#define WM_RESIZE_EDGE_DP 24.0f

typedef struct { int minW, maxW, minH, maxH; } WmResizeLimits;

/* Parses com.oculus.vrshell.free_resizing_limits ("minW,maxW,minH,maxH").
 * Anything but exactly four integers gives the default (all caps). The
 * result is forced into VrShell's fixed window; 0 for a max = the cap. */
WmResizeLimits wm_resize_limits(const char *metaData);
void wm_resize_clamp(const WmResizeLimits *l, int *wPx, int *hPx);
/* True when u (0..1 across the window) is within 24 dp of a side edge. */
bool wm_on_resize_edge(const WmDensity *d, int wPx, float u);

/* ---- Desktop: monitors and the side-by-side layout -------------------- */

#define WM_EMPTY_MONITOR_W_DP 800.0f
#define WM_EMPTY_MONITOR_H_DP 500.0f
#define WM_DESKTOP_MARGIN_DP  16.0f
#define WM_MAX_LAYOUT         8

/* Bounds in (yaw radians, height metres), as VrShell keeps them. */
typedef struct { float yawMin, yawMax, yMin, yMax; } WmBounds;

/* Side-by-side layout of a row of windows around the user. Input: each
 * window's width in pixels, which one (if any) is being resized, and the
 * gap between windows in dp. The resizing window stays where it is
 * (anchorPx); with none resizing the middle one (n/2) is the anchor and
 * goes back to offset 0. Others are packed outwards at half widths plus the
 * gap: lower indices to the left (positive yaw), higher to the right.
 * Writes each window's centre offset in pixels and its yaw in radians. */
void wm_side_by_side(const WmDensity *d, const int *widthPx, int n, int resizing,
                     int anchorPx, float gapDp, int *offsetPx, float *yaw);

/* Bounds of an empty monitor around its centre: 800 x 500 dp (yaw from
 * the pixel angle, height from metres per pixel at `radius`). With a
 * control bar the bottom reaches 40 dp lower, as in VrShell. */
WmBounds wm_empty_monitor_bounds(const WmDensity *d, float radius, bool withControlBar);

/* Bounds of the desktop: union of window bounds, grown by 16 dp. */
WmBounds wm_desktop_bounds(const WmDensity *d, float radius, const int *offsetPx,
                           const int *widthPx, const int *heightPx, int n);

/* ---- Control bar under a window ------------------------------------- */

#define WM_CONTROL_BAR_H_DP     40.0f  /* strip height */
#define WM_CONTROL_BAR_MIN_W_PX 100    /* narrower hosts get no strip */

/* The strip's width in pixels for a host window: the host's width in its
 * own units (flat: metres; landscape cylinder: yaw radians) over the
 * host's layer scale times one pixel's size, rounded. 0 = no strip (host
 * narrower than 100 px, zero or negative scale, or a shape VrShell
 * refuses: only flat and landscape cylinder host a strip). */
int wm_control_bar_width(const WmDensity *d, WmShape hostShape, float hostWidth,
                         float hostLayerScale, float radius);

/* When the host is clipped at its sides (visible part [visLeft, visRight]
 * of full extent [left, right], in the host's units), the strip is cropped
 * by the same fractions. Writes the crop (x, w) for the strip. */
void wm_control_bar_crop(float left, float right, float visLeft, float visRight,
                         float *cropX, float *cropW);

/* World point at texture coordinates (u, v) on a panel (0,0 top left),
 * the inverse of wm_hit. VrShell uses (0.5, 0) for a panel's top edge.
 * False for a hidden panel. */
bool wm_uv_to_world(const WmPresentation *pr, float u, float v, WmVec3 *world);

/* Surface normal of a panel at texture coordinates (u, v), in world space,
 * pointing to the user's side (flat: the front; cylinder: toward the axis).
 * VrShell's own helper returns the opposite direction; Betta keeps the
 * user-side convention of wm_panel_distance. False for a hidden panel. */
bool wm_uv_normal(const WmPresentation *pr, float u, float v, WmVec3 *normal);

/* Distance along a ray (from `start` in direction `dir`, any length) to a
 * panel's whole surface, ignoring its edges: a flat panel's plane, hit
 * from either side, or the full cylinder its arc lies on, crossed going
 * outward (the user's side is inside). VrShell measures this for a held
 * panel whose ray has slid off it. False when the ray runs away from the
 * surface or the panel is hidden. Which cylinder crossing VrShell keeps
 * for a ray starting outside was not read; Betta keeps the outward one. */
bool wm_ray_surface_distance(const WmPresentation *pr, WmVec3 start, WmVec3 dir, float *dist);

/* ---- Proximity (poke) ------------------------------------------------- */

/* Signed distance (metres) from a point to a panel's surface and the
 * surface normal there, VrShell's measure for poking. Positive on the
 * user's side: in front of a flat panel (+Z), inside a cylinder (toward
 * its axis). The normal always points to the user's side (flat: the front
 * normal; cylinder: toward the axis, or +X when the point is on the axis).
 * False for a hidden panel. */
bool wm_panel_distance(const WmPresentation *pr, WmVec3 point, float *distance,
                       WmVec3 *normal);

/* ---- Adaptability (desktop vs tablet distance) ------------------------ */

#define WM_ADAPT_HANDLE_BEYOND_MIN 0.2f

typedef struct {
    float radius;        /* current */
    float radiusMin;
    float handleRadius;  /* where the move handle starts */
} WmAdapt;

/* Returns false when radius < radiusMin (VrShell treats that as a bug). */
bool wm_adapt_init(WmAdapt *a, float radius, float radiusMin);

/* ---- Transitions ------------------------------------------------------ */

/* A 0..1 value that walks linearly to its target over `duration` seconds,
 * stepping by the frame time clamped to 10..33.3 ms (so a hitch never jumps
 * it). A duration <= 0 snaps. Returns true once at the target. */
typedef struct { float value; float duration; double lastTime; } WmFade;

bool wm_fade_step(WmFade *f, float target, double nowSeconds);

#ifdef __cplusplus
}
#endif
#endif
