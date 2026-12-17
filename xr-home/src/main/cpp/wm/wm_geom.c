/* Betta window manager geometry. See wm_geom.h and
 * docs/vrshell-native-port.md for what each part matches in VrShell. */
#include "wm_geom.h"

#include <errno.h>
#include <math.h>
#include <stdlib.h>
#include <string.h>

#define TAU 6.28318530717958647692f

/* ---- small vector helpers ---- */

static WmVec3 v3(float x, float y, float z) { WmVec3 r = {x, y, z}; return r; }
static WmVec3 add(WmVec3 a, WmVec3 b) { return v3(a.x + b.x, a.y + b.y, a.z + b.z); }
static WmVec3 sub(WmVec3 a, WmVec3 b) { return v3(a.x - b.x, a.y - b.y, a.z - b.z); }
static WmVec3 scale(WmVec3 a, float s) { return v3(a.x * s, a.y * s, a.z * s); }

static WmVec3 qrot(WmQuat q, WmVec3 v) {
    /* v' = v + 2w(u x v) + 2u x (u x v) */
    WmVec3 u = v3(q.x, q.y, q.z);
    WmVec3 t = v3(2.f * (u.y * v.z - u.z * v.y), 2.f * (u.z * v.x - u.x * v.z),
                  2.f * (u.x * v.y - u.y * v.x));
    return v3(v.x + q.w * t.x + (u.y * t.z - u.z * t.y),
              v.y + q.w * t.y + (u.z * t.x - u.x * t.z),
              v.z + q.w * t.z + (u.x * t.y - u.y * t.x));
}

static WmQuat qconj(WmQuat q) { WmQuat r = {-q.x, -q.y, -q.z, q.w}; return r; }

static WmQuat qmul(WmQuat a, WmQuat b) {
    WmQuat r = {a.w * b.x + a.x * b.w + a.y * b.z - a.z * b.y,
                a.w * b.y - a.x * b.z + a.y * b.w + a.z * b.x,
                a.w * b.z + a.x * b.y - a.y * b.x + a.z * b.w,
                a.w * b.w - a.x * b.x - a.y * b.y - a.z * b.z};
    return r;
}

static WmQuat qyaw(float yaw) {
    WmQuat r = {0.f, sinf(yaw * 0.5f), 0.f, cosf(yaw * 0.5f)};
    return r;
}

static WmVec3 to_local(const WmPose *p, WmVec3 w) { return qrot(qconj(p->q), sub(w, p->p)); }
static WmVec3 to_world(const WmPose *p, WmVec3 l) { return add(qrot(p->q, l), p->p); }

WmVec3 wm_qrot(WmQuat q, WmVec3 v) { return qrot(q, v); }
WmVec3 wm_to_local(const WmPose *p, WmVec3 w) { return to_local(p, w); }
WmVec3 wm_to_world(const WmPose *p, WmVec3 l) { return to_world(p, l); }

/* ---- pixel model ---- */

static bool parse_int(const char *s, long *out) {
    if (!s || !*s) return false;
    char *end;
    errno = 0;
    long v = strtol(s, &end, 10);
    if (errno || end == s) return false;
    while (*end == ' ') end++;
    if (*end) return false;
    *out = v;
    return true;
}

WmDensity wm_density(const char *displayDensityProp, const char *layoutScaleProp,
                     bool overrideOn, int ppdOverride, float layoutScaleOverride) {
    WmDensity d = {WM_PPD_DEFAULT, WM_LAYOUT_SCALE_DEFAULT};
    long ppd;
    if (parse_int(displayDensityProp, &ppd) && ppd > 0) d.ppd = (float)ppd;
    if (layoutScaleProp && *layoutScaleProp) {
        char *end;
        float s = strtof(layoutScaleProp, &end);
        if (end != layoutScaleProp && s > 0.f) d.layoutScale = s;
    }
    if (overrideOn) {
        int p = ppdOverride;
        if (p < WM_PPD_OVERRIDE_MIN) p = WM_PPD_OVERRIDE_MIN;
        if (p > WM_PPD_OVERRIDE_MAX) p = WM_PPD_OVERRIDE_MAX;
        d.ppd = (float)p;
        float s = layoutScaleOverride;
        if (!(s >= WM_LAYOUT_SCALE_MIN)) s = WM_LAYOUT_SCALE_MIN; /* NaN too */
        if (s > WM_LAYOUT_SCALE_MAX) s = WM_LAYOUT_SCALE_MAX;
        d.layoutScale = s;
    }
    return d;
}

int wm_dp_to_px(const WmDensity *d, float dp) { return (int)lroundf(d->layoutScale * dp); }
float wm_px_angle(const WmDensity *d) { return TAU / (d->ppd * 360.f); }
float wm_px_metres(const WmDensity *d, float radius) { return radius * TAU / (d->ppd * 360.f); }
float wm_metres_px(const WmDensity *d, float radius) { return (d->ppd * 360.f) / (radius * TAU); }

int wm_metres_to_px(const WmDensity *d, float radius, float layerScale, float metres) {
    if (radius <= 0.f || layerScale <= 0.f) return 0;
    return (int)lroundf(metres * wm_metres_px(d, radius) / layerScale);
}

/* ---- presentation ---- */

static float clamp01(float v) { return v < 0.f ? 0.f : v > 1.f ? 1.f : v; }

bool wm_present(const WmDensity *d, WmShape shape, int wPx, int hPx, float radius,
                float layerScale, WmCrop crop, WmPose pose, WmPresentation *out) {
    memset(out, 0, sizeof *out);
    out->shape = WM_SHAPE_HIDDEN;
    out->pose = pose;
    if (wPx <= 0 || hPx <= 0 || radius <= 0.f || layerScale <= 0.f || shape == WM_SHAPE_HIDDEN)
        return false;
    crop.w = clamp01(crop.w);
    crop.h = clamp01(crop.h);
    if (crop.w <= 0.f || crop.h <= 0.f) return false;

    /* VrShell scales the metres-per-pixel by the layer scale. */
    float m = wm_px_metres(d, radius) * layerScale;
    /* Offset of the shown part's centre from the full panel's centre, px. */
    float cx = (crop.x + crop.w * 0.5f - 0.5f) * (float)wPx;
    float cy = (crop.y + crop.h * 0.5f - 0.5f) * (float)hPx;
    bool portrait = shape == WM_SHAPE_CYL_PORTRAIT;
    float arcPx = portrait ? crop.h * hPx : crop.w * wPx;
    float tallPx = portrait ? crop.w * wPx : crop.h * hPx;

    if (shape == WM_SHAPE_EQUIRECT_360 || shape == WM_SHAPE_EQUIRECT_180) shape = WM_SHAPE_FLAT;
    out->shape = shape;
    out->radius = radius;
    out->widthM = arcPx * m;
    out->heightM = tallPx * m;
    switch (shape) {
    case WM_SHAPE_FLAT:
    case WM_SHAPE_SCREEN:
        out->widthM = crop.w * wPx * m;
        out->heightM = crop.h * hPx * m;
        out->pose.p = to_world(&pose, v3(cx * m, -cy * m, 0.f));
        return true;
    case WM_SHAPE_CYL_LANDSCAPE:
    case WM_SHAPE_CYL_PORTRAIT: {
        out->centralAngle = out->widthM / radius;
        if (out->centralAngle > TAU) out->centralAngle = TAU;
        /* Shift the arc so the shown part sits where it was on the full
         * panel: along the arc by a yaw, across it by height. */
        float along = portrait ? -cy : cx;
        float across = portrait ? cx : -cy;
        out->pose.q = qmul(pose.q, qyaw(-along * m / radius));
        out->pose.p = to_world(&pose, v3(0.f, across * m, 0.f));
        return true;
    }
    default:
        out->shape = WM_SHAPE_HIDDEN;
        return false;
    }
}

static bool hit_impl(const WmPresentation *pr, WmVec3 start, WmVec3 dir, float maxLen,
                     bool frontOnly, float *u, float *v, WmVec3 *hit) {
    WmVec3 a = to_local(&pr->pose, start);
    WmVec3 b = to_local(&pr->pose, add(start, scale(dir, maxLen)));
    float hu, hv;
    WmVec3 lp;
    switch (pr->shape) {
    case WM_SHAPE_FLAT:
    case WM_SHAPE_SCREEN: {
        /* The segment must cross the panel's plane (either way, as in
         * VrShell). */
        if (frontOnly ? !(a.z > 0.f && b.z < 0.f)
                      : !((a.z > 0.f && b.z <= 0.f) || (a.z < 0.f && b.z >= 0.f)))
            return false;
        float t = a.z / (a.z - b.z);
        lp = add(a, scale(sub(b, a), t));
        hu = lp.x / pr->widthM + 0.5f;
        hv = 0.5f - lp.y / pr->heightM;
        break;
    }
    case WM_SHAPE_CYL_LANDSCAPE:
    case WM_SHAPE_CYL_PORTRAIT: {
        /* Inside-out: start inside the circle, end outside it. */
        float r = pr->radius;
        float ra = sqrtf(a.x * a.x + a.z * a.z), rb = sqrtf(b.x * b.x + b.z * b.z);
        if (ra >= r || rb <= r) return false;
        WmVec3 dl = sub(b, a);
        float qa = dl.x * dl.x + dl.z * dl.z;
        float qb = 2.f * (a.x * dl.x + a.z * dl.z);
        float qc = a.x * a.x + a.z * a.z - r * r;
        float disc = qb * qb - 4.f * qa * qc;
        if (qa <= 0.f || disc < 0.f) return false;
        float t = (-qb + sqrtf(disc)) / (2.f * qa);
        lp = add(a, scale(dl, t));
        float theta = atan2f(lp.x, -lp.z); /* 0 at the arc's middle, + right */
        float lu = 0.5f + theta / pr->centralAngle;
        float lv = 0.5f - lp.y / pr->heightM;
        if (pr->shape == WM_SHAPE_CYL_PORTRAIT) {
            hu = lv;
            hv = 1.f - lu;
        } else {
            hu = lu;
            hv = lv;
        }
        break;
    }
    default:
        return false;
    }
    if (hu < 0.f || hu > 1.f || hv < 0.f || hv > 1.f) return false;
    if (u) *u = hu;
    if (v) *v = hv;
    if (hit) *hit = to_world(&pr->pose, lp);
    return true;
}

bool wm_uv_to_world(const WmPresentation *pr, float u, float v, WmVec3 *world) {
    WmVec3 lp;
    switch (pr->shape) {
    case WM_SHAPE_FLAT:
    case WM_SHAPE_SCREEN:
        lp = v3((u - 0.5f) * pr->widthM, (0.5f - v) * pr->heightM, 0.f);
        break;
    case WM_SHAPE_CYL_LANDSCAPE:
    case WM_SHAPE_CYL_PORTRAIT: {
        float lu = u, lv = v;
        if (pr->shape == WM_SHAPE_CYL_PORTRAIT) { /* undo wm_hit's swap */
            lu = 1.f - v;
            lv = u;
        }
        float theta = (lu - 0.5f) * pr->centralAngle;
        lp = v3(pr->radius * sinf(theta), (0.5f - lv) * pr->heightM, -pr->radius * cosf(theta));
        break;
    }
    default:
        return false;
    }
    if (world) *world = to_world(&pr->pose, lp);
    return true;
}

bool wm_panel_distance(const WmPresentation *pr, WmVec3 point, float *distance,
                       WmVec3 *normal) {
    WmVec3 lp = to_local(&pr->pose, point);
    WmVec3 n;
    float d;
    switch (pr->shape) {
    case WM_SHAPE_FLAT:
    case WM_SHAPE_SCREEN:
        d = lp.z;
        n = (WmVec3){0.f, 0.f, 1.f};
        break;
    case WM_SHAPE_CYL_LANDSCAPE:
    case WM_SHAPE_CYL_PORTRAIT: {
        float r = sqrtf(lp.x * lp.x + lp.z * lp.z);
        d = pr->radius - r;
        n = r > 0.f ? (WmVec3){-lp.x / r, 0.f, -lp.z / r} : (WmVec3){1.f, 0.f, 0.f};
        break;
    }
    default:
        return false;
    }
    if (distance) *distance = d;
    if (normal) *normal = wm_qrot(pr->pose.q, n);
    return true;
}

bool wm_hit(const WmPresentation *pr, WmVec3 start, WmVec3 dir, float maxLen,
            float *u, float *v, WmVec3 *hit) {
    return hit_impl(pr, start, dir, maxLen, false, u, v, hit);
}

bool wm_hit_handle(const WmPresentation *pr, WmVec3 start, WmVec3 dir, float maxLen,
                   float *u, float *v, WmVec3 *hit) {
    return hit_impl(pr, start, dir, maxLen, true, u, v, hit);
}

/* ---- resizing ---- */

WmResizeLimits wm_resize_limits(const char *metaData) {
    WmResizeLimits l = {0, 0, 0, 0};
    if (metaData) {
        long vals[5];
        int n = 0;
        const char *s = metaData;
        char buf[32];
        bool ok = true;
        while (ok) {
            const char *comma = strchr(s, ',');
            size_t len = comma ? (size_t)(comma - s) : strlen(s);
            if (len >= sizeof buf || n == 5) { ok = false; break; }
            memcpy(buf, s, len);
            buf[len] = 0;
            char *p = buf;
            while (*p == ' ') p++;
            if (!parse_int(p, &vals[n++])) ok = false;
            if (!comma) break;
            s = comma + 1;
        }
        if (ok && n == 4) {
            l.minW = (int)vals[0];
            l.maxW = (int)vals[1];
            l.minH = (int)vals[2];
            l.maxH = (int)vals[3];
        }
    }
    if (l.minW < WM_RESIZE_MIN_W) l.minW = WM_RESIZE_MIN_W;
    if (l.maxW <= 0 || l.maxW > WM_RESIZE_MAX_W) l.maxW = WM_RESIZE_MAX_W;
    if (l.minH < WM_RESIZE_MIN_H) l.minH = WM_RESIZE_MIN_H;
    if (l.maxH <= 0 || l.maxH > WM_RESIZE_MAX_H) l.maxH = WM_RESIZE_MAX_H;
    if (l.minW > l.maxW) l.minW = l.maxW;
    if (l.minH > l.maxH) l.minH = l.maxH;
    return l;
}

void wm_resize_clamp(const WmResizeLimits *l, int *wPx, int *hPx) {
    if (*wPx < l->minW) *wPx = l->minW;
    if (*wPx > l->maxW) *wPx = l->maxW;
    if (*hPx < l->minH) *hPx = l->minH;
    if (*hPx > l->maxH) *hPx = l->maxH;
}

bool wm_on_resize_edge(const WmDensity *d, int wPx, float u) {
    if (wPx <= 0) return false;
    float f = d->layoutScale * WM_RESIZE_EDGE_DP / (float)wPx;
    return u < f || u > 1.f - f;
}

/* ---- side-by-side desktop ---- */

void wm_side_by_side(const WmDensity *d, const int *widthPx, int n, int resizing,
                     int anchorPx, float gapDp, int *offsetPx, float *yaw) {
    if (n <= 0) return;
    int anchor = (resizing >= 0 && resizing < n) ? resizing : n / 2;
    int anchorOff = (resizing >= 0 && resizing < n) ? anchorPx : 0;
    /* VrShell keeps the gap as gapDp x layout scale, truncated per step. */
    float gap = gapDp * d->layoutScale;
    float pa = wm_px_angle(d);

    offsetPx[anchor] = anchorOff;
    float run = gap + (float)(widthPx[anchor] / 2);
    for (int i = anchor - 1; i >= 0; i--) {
        offsetPx[i] = (int)run + anchorOff + widthPx[i] / 2;
        run = (float)(int)run + gap + (float)widthPx[i];
    }
    run = -(gap + (float)(widthPx[anchor] / 2));
    for (int i = anchor + 1; i < n; i++) {
        offsetPx[i] = (int)run + anchorOff - widthPx[i] / 2;
        run = (float)(int)run - (gap + (float)widthPx[i]);
    }
    for (int i = 0; i < n; i++) yaw[i] = pa * (float)offsetPx[i];
}

WmBounds wm_empty_monitor_bounds(const WmDensity *d, float radius, bool withControlBar) {
    float pa = wm_px_angle(d), pm = wm_px_metres(d, radius);
    float w = (float)wm_dp_to_px(d, WM_EMPTY_MONITOR_W_DP);
    float h = (float)wm_dp_to_px(d, WM_EMPTY_MONITOR_H_DP);
    WmBounds b = {-w * 0.5f * pa, w * 0.5f * pa, -h * 0.5f * pm, h * 0.5f * pm};
    if (withControlBar) b.yMin -= (float)wm_dp_to_px(d, WM_CONTROL_BAR_H_DP) * pm;
    return b;
}

WmBounds wm_desktop_bounds(const WmDensity *d, float radius, const int *offsetPx,
                           const int *widthPx, const int *heightPx, int n) {
    WmBounds b = {0, 0, 0, 0};
    float pa = wm_px_angle(d), pm = wm_px_metres(d, radius);
    for (int i = 0; i < n; i++) {
        float w = widthPx[i] > 0 ? (float)widthPx[i] : (float)wm_dp_to_px(d, WM_EMPTY_MONITOR_W_DP);
        float h = heightPx[i] > 0 ? (float)heightPx[i] : (float)wm_dp_to_px(d, WM_EMPTY_MONITOR_H_DP);
        float y0 = (float)offsetPx[i] * pa - w * 0.5f * pa, y1 = y0 + w * pa;
        float h0 = -h * 0.5f * pm, h1 = h * 0.5f * pm;
        if (i == 0 || y0 < b.yawMin) b.yawMin = y0;
        if (i == 0 || y1 > b.yawMax) b.yawMax = y1;
        if (i == 0 || h0 < b.yMin) b.yMin = h0;
        if (i == 0 || h1 > b.yMax) b.yMax = h1;
    }
    float m = (float)wm_dp_to_px(d, WM_DESKTOP_MARGIN_DP);
    b.yawMin -= m * pa;
    b.yawMax += m * pa;
    b.yMin -= m * pm;
    b.yMax += m * pm;
    return b;
}

/* ---- control bar ---- */

int wm_control_bar_width(const WmDensity *d, WmShape shape, float hostWidth, float layerScale,
                         float radius) {
    if (layerScale <= 0.f || hostWidth <= 0.f) return 0;
    float unit;
    if (shape == WM_SHAPE_CYL_LANDSCAPE) unit = wm_px_angle(d);
    else if (shape == WM_SHAPE_FLAT) unit = wm_px_metres(d, radius);
    else return 0;
    if (unit <= 0.f) return 0;
    int w = (int)lroundf(hostWidth / (layerScale * unit));
    return w < WM_CONTROL_BAR_MIN_W_PX ? 0 : w;
}

void wm_control_bar_crop(float left, float right, float visLeft, float visRight,
                         float *cropX, float *cropW) {
    float span = right - left;
    float l = 0.f, r = 0.f;
    if (span > 0.f) {
        if (visLeft > left) l = (visLeft - left) / span;
        if (visRight < right) r = (right - visRight) / span;
    }
    *cropX = l;
    *cropW = 1.f - r - l;
    if (*cropW < 0.f) *cropW = 0.f;
}

/* ---- adaptability ---- */

bool wm_adapt_init(WmAdapt *a, float radius, float radiusMin) {
    a->radiusMin = radiusMin;
    a->handleRadius = radiusMin + WM_ADAPT_HANDLE_BEYOND_MIN;
    a->radius = radius < radiusMin ? radiusMin : radius;
    return radius >= radiusMin;
}

/* ---- transitions ---- */

bool wm_fade_step(WmFade *f, float target, double now) {
    float v = f->value;
    if (f->duration <= 0.f) {
        v = target;
    } else if (v != target) {
        float dt = (float)(now - f->lastTime);
        if (dt > 1.f / 30.f) dt = 1.f / 30.f;
        if (dt < 0.01f) dt = 0.01f;
        float step = dt / f->duration;
        if (target > v) v = (v + step < target) ? v + step : target;
        else v = (v - step > target) ? v - step : target;
    }
    f->value = clamp01(v);
    f->lastTime = now;
    return f->value == target;
}

bool wm_uv_in_crop(float u, float v, WmCrop crop) {
    if (u < 0.f || u > 1.f || v < 0.f || v > 1.f) return false;
    if (u < crop.x || u > crop.x + crop.w) return false;
    return v >= crop.y && v <= crop.y + crop.h;
}

void wm_uv_clamp_crop(WmCrop crop, float *u, float *v) {
    float ur = crop.x + crop.w, vb = crop.y + crop.h;
    if (*u > ur) *u = ur;
    if (*u < crop.x) *u = crop.x;
    if (*v > vb) *v = vb;
    if (*v < crop.y) *v = crop.y;
}

WmCrop wm_tex_fit(int mode, WmCrop rect, float contentAspect, float rectAspect) {
    if (mode != 1 || contentAspect <= 0.f || rectAspect <= 0.f) return rect;
    WmCrop r = rect;
    if (contentAspect <= rectAspect) {
        float k = contentAspect / rectAspect;
        r.x = rect.x + rect.w * (1.f - k) * 0.5f;
        r.w = rect.w * k;
    } else {
        float k = rectAspect / contentAspect;
        r.y = rect.y + rect.h * (1.f - k) * 0.5f;
        r.h = rect.h * k;
    }
    return r;
}

int wm_corner_segments(float radiusPx) {
    int n = (int)(radiusPx * 0.417f);
    return n < 1 ? 1 : n;
}

int wm_rounded_outline(WmRoundCorners corners, float wPx, float hPx, float radiusPx,
                       float *xy, int max) {
    /* corners in outline order: bottom-left, bottom-right, top-right, top-left */
    static const bool rounded[5][4] = {
        {true, true, true, true},     /* all */
        {true, false, false, true},   /* left */
        {false, true, true, false},   /* right */
        {false, false, true, true},   /* top */
        {true, true, false, false},   /* bottom */
    };
    static const float sx[4] = {0.f, 1.f, 1.f, 0.f}, sy[4] = {0.f, 0.f, 1.f, 1.f};
    int type = (int)corners;
    if (type < 0 || type > 4) type = 0;
    float ru = (wPx > 0.f) ? radiusPx / wPx : 0.f;
    float rv = (hPx > 0.f) ? radiusPx / hPx : 0.f;
    float maxU = (type == WM_ROUND_LEFT || type == WM_ROUND_RIGHT) ? 1.f : 0.5f;
    float maxV = (type == WM_ROUND_TOP || type == WM_ROUND_BOTTOM) ? 1.f : 0.5f;
    bool round = ru > 0.f && rv > 0.f && ru <= maxU && rv <= maxV;
    int n = wm_corner_segments(radiusPx);
    int count = 0;
    for (int k = 0; k < 4; k++) count += (round && rounded[type][k]) ? n + 1 : 1;
    if (count > max) return 0;
    int o = 0;
    for (int k = 0; k < 4; k++) {
        if (!(round && rounded[type][k])) {
            xy[o++] = sx[k] * 2.f - 1.f;
            xy[o++] = sy[k] * 2.f - 1.f;
            continue;
        }
        /* centre of the arc in 0..1 panel fractions */
        float cx = sx[k] ? 1.f - ru : ru, cy = sy[k] ? 1.f - rv : rv;
        float a0 = 3.14159265f + (float)k * 1.57079633f;   /* BL starts at 180 deg */
        for (int i = 0; i <= n; i++) {
            float a = a0 + 1.57079633f * (float)i / (float)n;
            float fx = cx + ru * cosf(a), fy = cy + rv * sinf(a);
            xy[o++] = fx * 2.f - 1.f;
            xy[o++] = fy * 2.f - 1.f;
        }
    }
    return count;
}

int wm_curved_quad_strips(float lengthPx, float radiusPx, int cornerSegs, bool roundedStart,
                          bool roundedEnd, bool *invalid) {
    float middle = lengthPx - (roundedStart ? radiusPx : 0.f) - (roundedEnd ? radiusPx : 0.f);
    if (invalid) *invalid = middle < -0.0001f;
    int n = (int)(middle / 13.f) - 1;
    if (n < 0) n = 0;
    if (roundedStart) n += cornerSegs;
    if (roundedEnd) n += cornerSegs;
    return n;
}

bool wm_uv_normal(const WmPresentation *pr, float u, float v, WmVec3 *normal) {
    WmVec3 n;
    switch (pr->shape) {
    case WM_SHAPE_FLAT:
    case WM_SHAPE_SCREEN:
        n = v3(0.f, 0.f, 1.f);
        break;
    case WM_SHAPE_CYL_LANDSCAPE:
    case WM_SHAPE_CYL_PORTRAIT: {
        float lu = pr->shape == WM_SHAPE_CYL_PORTRAIT ? 1.f - v : u;
        float theta = (lu - 0.5f) * pr->centralAngle;
        n = v3(-sinf(theta), 0.f, cosf(theta));
        break;
    }
    default:
        return false;
    }
    if (normal) *normal = qrot(pr->pose.q, n);
    return true;
}

bool wm_ray_surface_distance(const WmPresentation *pr, WmVec3 start, WmVec3 dir, float *dist) {
    WmVec3 a = to_local(&pr->pose, start);
    WmVec3 d = qrot(qconj(pr->pose.q), dir);
    float t;
    switch (pr->shape) {
    case WM_SHAPE_FLAT:
    case WM_SHAPE_SCREEN:
        if (d.z == 0.f) return false;
        t = -a.z / d.z;
        if (t < 0.f) return false;
        break;
    case WM_SHAPE_CYL_LANDSCAPE:
    case WM_SHAPE_CYL_PORTRAIT: {
        float r = pr->radius;
        float qa = d.x * d.x + d.z * d.z;
        float qb = 2.f * (a.x * d.x + a.z * d.z);
        float qc = a.x * a.x + a.z * a.z - r * r;
        float disc = qb * qb - 4.f * qa * qc;
        if (qa <= 0.f || disc < 0.f) return false;
        t = (-qb + sqrtf(disc)) / (2.f * qa);
        if (t < 0.f) return false;
        break;
    }
    default:
        return false;
    }
    if (dist) *dist = t * sqrtf(d.x * d.x + d.y * d.y + d.z * d.z);
    return true;
}
