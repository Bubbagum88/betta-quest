// Betta Home, native side: the OpenXR session, a room, pointers and panels.
// Written from the OpenXR 1.0 specification and the Khronos headers only; no
// Meta code or headers. Every extension used beyond the two required ones
// (KHR_android_create_instance, KHR_opengl_es_enable) is a Khronos registry
// one, optional and checked first, so Home runs on any conformant runtime
// (Monado on Lineage). Hands: XR_EXT_hand_tracking plus
// XR_FB_hand_tracking_aim (a hand's pointing ray and pinch, spec 39), used
// only when both are offered.
//
// A frame, in layer order (see docs/HOME-RENDERING.md): the room as one
// projection layer; one quad layer per panel, where Java draws Betta's views
// on a VirtualDisplay whose Surface feeds a SurfaceTexture (an OES texture
// made here) and the texture is copied into the quad's swapchain only when the
// surface has a new frame or the cursor moved; then a second projection layer
// holding only the lasers and controller outlines, so panels never hide them.
// "prof" lines in the log say where each frame's time goes.
#include <jni.h>
#include <math.h>
#include <stdbool.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/system_properties.h>
#include <time.h>
#include <unistd.h>
#include <android/log.h>
#include "env.h"
#include "wm/wm_geom.h"
#include "wm/wm_input.h"
#include <EGL/egl.h>
#include <EGL/eglext.h>
#include <GLES3/gl3.h>
#include <GLES2/gl2ext.h>

#ifndef XR_USE_PLATFORM_ANDROID
#define XR_USE_PLATFORM_ANDROID
#endif
#ifndef XR_USE_GRAPHICS_API_OPENGL_ES
#define XR_USE_GRAPHICS_API_OPENGL_ES
#endif
#include <openxr/openxr.h>
#include <openxr/openxr_platform.h>

#define TAG "BettaHome"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)
#define CHECK(call)                                                          \
    do {                                                                     \
        XrResult r_ = (call);                                                \
        if (XR_FAILED(r_)) { LOGE("%s failed: %d", #call, r_); goto fail; } \
    } while (0)

// Panels: Betta's screen (index 0) and app windows. Java owns their
// surfaces and decides their sizes and places.
#define MAX_PANELS 16

enum { HAND_LEFT, HAND_RIGHT, HANDS };
#define MAX_BOUNDARY 64      // Monado keeps at most 64 boundary points (core Playspace.MAX_POINTS)

typedef struct {
    XrSwapchain handle;
    uint32_t count, width, height;
    XrSwapchainImageOpenGLESKHR *images;
    GLuint *fbos;
} Chain;

typedef struct {
    bool used;
    Chain chain;
    GLuint texture;          // the OES texture Java's SurfaceTexture fills
    XrPosef pose;            // centre, in the app space; faces +z locally
    float widthM, heightM;   // size in metres
    bool drawn;              // the chain holds a released image of the current size
    bool hidden;             // minimised: not drawn, not hit
    bool passive;            // drawn but never hit: the pointer sees through it (a drag's icon)
    float rTop, rBottom;     // corner radius in image pixels, top and bottom edges (0: square)
    float handleZone;        // resize corners: zone in image pixels (0: not resizable, none drawn)
    float pitch;             // tilt about the panel's own x axis, radians (negative: face turned up)
    float barGap;            // a bar-like panel: metres of space between it and the panel above it
    float curU, curV, curOn; // the cursor as last drawn
} Panel;

typedef struct {
    // OpenXR
    XrInstance instance;
    XrSystemId system;
    XrSession session;
    XrSpace space;          // LOCAL, moved to the head by recenter(); STAGE only if LOCAL fails
    XrSpace base;           // LOCAL as the runtime made it, the reference recenter() offsets
    XrSpace view;           // the head
    XrSpace stageSpace;     // STAGE, only to report the controllers where Monado's floor and boundary live
    float stageGrip[HANDS][4];  // each grip's x, y, z in STAGE and 1 when valid (Guardian setup)
    // The play-area boundary Monado keeps (docs/PLAYSPACE-LINEAGE.md), x/z
    // pairs on the STAGE floor, set from Java on the render thread.
    float boundary[2 * MAX_BOUNDARY];
    int boundaryN;
    XrPosef stageInSpace;    // STAGE in the drawing space, this frame
    bool stageInSpaceValid;
    uint32_t dirtyMask;              // panels whose surface has a new frame (bit per slot)
    volatile bool wantRecenter;      // set when the session gains focus
    volatile float recenterHold;     // Monado's hold-to-recenter progress 0..1 (playspace file, via Java)
    XrTime recenterDoneAt;           // when the last recenter finished: the ring's closing animation
    volatile bool recenterDoneRequested;  // set by Java on a new recenter_seq; stamped next frame
    XrTime frameTime;                // this frame's predicted display time
    bool stage;
    XrSpace aim[HANDS];
    XrSpace grip[HANDS];     // where the controller is held, for drawing it
    XrAction gripAction;
    XrAction stickAction;     // the thumbstick (vector2): scrolls the panel under the pointer
    XrAction squeezeAction;   // the grip button: hold to move a window, the bar or the Library
    bool squeezed;            // the pointing hand's grip button is held (and Home has focus)
    float stickX, stickY;     // the pointing hand's thumbstick, -1..1, y up
    XrActionSet actions;
    XrAction aimAction, selectAction, backAction;
    bool selectDown[HANDS];          // each hand's trigger, for the outline and laser colour
    XrPath handPath[HANDS];
    // Hands (optional)
    bool handExts;           // both hand extensions enabled at instance creation
    XrHandTrackerEXT hand[HANDS];
    PFN_xrCreateHandTrackerEXT createHandTracker;
    PFN_xrLocateHandJointsEXT locateHandJoints;
    bool pinched[HANDS];     // last frame's pinch, to find a new pinch
    // Head gaze, used only while neither hand gives a pointing ray
    int gazePanel;           // panel the gaze rests on, -1 for none
    float gazeU, gazeV;      // where the dwell started
    XrTime gazeSince;
    bool gazeFired;          // this dwell already clicked; look away to rearm
    XrSessionState state;
    // Overlay mode (spec 42): a second session drawn over the running app,
    // above it in the compositor's order, with no room of its own.
    bool overlaySession;
    bool mainVisible;       // the main session's visibility, from the runtime
    unsigned long long inputSig;  // last logged input state (log_input), ~0 before the first
    bool running, exitRequested, quit;
    uint32_t viewCount;
    XrViewConfigurationView configViews[2];
    Chain eye[2];
    Chain overlay[2];  // lasers and controllers, a projection layer after the panels
    // [0] only: both views side by side in one image (eyeW/overW per view).
    uint32_t eyeW, eyeH, overW, overH;
    int64_t format;
    Panel panels[MAX_PANELS];
    // EGL / GL
    EGLDisplay display;
    EGLContext context;
    EGLSurface pbuffer;
    GLuint lineProgram, panelProgram, vbo;
    // Uniform locations, looked up once: glGetUniformLocation is a string search in the
    // driver and was called about ten times per frame.
    GLint lineMvpLoc, panelTexLoc, panelStLoc, panelSizeLoc, panelRadiiLoc, panelZoneLoc, panelCursorLoc;
    Env *env;                // the room behind the panels; null draws a plain grid
    // Pointer
    int activeHand;
    int hitPanel;            // -1: the pointer is on no panel
    bool pressed;
    bool back;               // B or Y went down this frame
    float u, v;
    XrVector3f hitPoint;     // where the pointer meets the panel, in the app space
    // A window being moved or resized by its control bar. While it runs, the
    // pointer stays captured by the bar (its plane, unbounded), and both panels
    // follow the ray in the same frame, so a fast hand cannot outrun the grab.
    struct {
        bool active, resize;
        float side;              // resize: +1 grabbed at the right (grip, right corners), -1 at the left
        int win, bar;
        float hitYaw0, hitY0, yaw0, y0, dist, widthM0, widthDeg0, lo, hi;
        float yaw, y, widthM, scale;
    } drag;
} Home;

// ---- small maths --------------------------------------------------------

static XrVector3f qrot(XrQuaternionf q, XrVector3f v) {
    // v' = v + 2 w (q x v) + 2 q x (q x v)
    XrVector3f u = {q.x, q.y, q.z};
    XrVector3f t = {2 * (u.y * v.z - u.z * v.y), 2 * (u.z * v.x - u.x * v.z),
                    2 * (u.x * v.y - u.y * v.x)};
    XrVector3f c = {u.y * t.z - u.z * t.y, u.z * t.x - u.x * t.z, u.x * t.y - u.y * t.x};
    return (XrVector3f){v.x + q.w * t.x + c.x, v.y + q.w * t.y + c.y, v.z + q.w * t.z + c.z};
}

// Column-major 4x4, as GL wants.
static void mat_mul(float *out, const float *a, const float *b) {
    float r[16];
    for (int c = 0; c < 4; c++)
        for (int row = 0; row < 4; row++) {
            float s = 0;
            for (int k = 0; k < 4; k++) s += a[k * 4 + row] * b[c * 4 + k];
            r[c * 4 + row] = s;
        }
    memcpy(out, r, sizeof r);
}

static void mat_projection(float *m, XrFovf fov, float nearZ, float farZ) {
    float l = tanf(fov.angleLeft), r = tanf(fov.angleRight);
    float d = tanf(fov.angleDown), u = tanf(fov.angleUp);
    float w = r - l, h = u - d;
    memset(m, 0, 16 * sizeof *m);
    m[0] = 2 / w;
    m[5] = 2 / h;
    m[8] = (r + l) / w;
    m[9] = (u + d) / h;
    m[10] = -(farZ + nearZ) / (farZ - nearZ);
    m[11] = -1;
    m[14] = -2 * farZ * nearZ / (farZ - nearZ);
}

// The view matrix: the inverse of the eye's pose.
static void mat_view(float *m, XrPosef p) {
    XrQuaternionf q = p.orientation;
    float x = q.x, y = q.y, z = q.z, w = q.w;
    float r[9] = {1 - 2 * (y * y + z * z), 2 * (x * y + w * z), 2 * (x * z - w * y),
                  2 * (x * y - w * z), 1 - 2 * (x * x + z * z), 2 * (y * z + w * x),
                  2 * (x * z + w * y), 2 * (y * z - w * x), 1 - 2 * (x * x + y * y)};
    // r is the rotation, column-major. Inverse = transpose; translation = -R^T t.
    XrVector3f t = p.position;
    memset(m, 0, 16 * sizeof *m);
    for (int c = 0; c < 3; c++)
        for (int row = 0; row < 3; row++) m[c * 4 + row] = r[row * 3 + c];
    m[12] = -(m[0] * t.x + m[4] * t.y + m[8] * t.z);
    m[13] = -(m[1] * t.x + m[5] * t.y + m[9] * t.z);
    m[14] = -(m[2] * t.x + m[6] * t.y + m[10] * t.z);
    m[15] = 1;
}

// ---- GL -----------------------------------------------------------------

static GLuint shader(GLenum type, const char *src) {
    GLuint s = glCreateShader(type);
    glShaderSource(s, 1, &src, NULL);
    glCompileShader(s);
    GLint ok = 0;
    glGetShaderiv(s, GL_COMPILE_STATUS, &ok);
    if (!ok) {
        char log[512];
        glGetShaderInfoLog(s, sizeof log, NULL, log);
        LOGE("shader: %s", log);
    }
    return s;
}

static GLuint program(const char *vs, const char *fs) {
    GLuint p = glCreateProgram();
    glAttachShader(p, shader(GL_VERTEX_SHADER, vs));
    glAttachShader(p, shader(GL_FRAGMENT_SHADER, fs));
    glLinkProgram(p);
    GLint ok = 0;
    glGetProgramiv(p, GL_LINK_STATUS, &ok);
    if (!ok) LOGE("program link failed");
    return p;
}

static const char *kLineVs =
    "#version 300 es\n"
    "uniform mat4 mvp;\n"
    "layout(location=0) in vec3 pos;\n"
    "layout(location=1) in vec4 col;\n"
    "out vec4 c;\n"
    "void main(){ c = col; gl_Position = mvp * vec4(pos, 1.0); }\n";
static const char *kLineFs =
    "#version 300 es\n"
    "precision mediump float;\n"
    "in vec4 c; out vec4 o;\n"
    "void main(){ o = c; }\n";
// Full-screen copy of the OES texture, plus a round cursor, with the corners
// rounded: outside a rounded rectangle of radius "radius" pixels the image is
// transparent (premultiplied alpha, a 1 px soft edge), and the quad layer is
// submitted with source alpha, so every panel reads as a rounded card as on
// stock Betta (where VrShell rounds the panel surface).
static const char *kPanelVs =
    "#version 300 es\n"
    "out vec2 uv;\n"
    "void main(){\n"
    "  vec2 p = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));\n"
    "  uv = p; gl_Position = vec4(p * 2.0 - 1.0, 0.0, 1.0);\n"
    "}\n";
static const char *kPanelFs =
    "#version 300 es\n"
    "#extension GL_OES_EGL_image_external_essl3 : require\n"
    "precision mediump float;\n"
    "uniform samplerExternalOES tex;\n"
    "uniform mat4 stMatrix;\n"
    "uniform vec3 cursor;\n"  // u, v (top-left origin), visible
    "uniform vec2 size;\n"    // the panel in pixels
    "uniform vec2 radii;\n"   // corner radius in pixels: top edge, bottom edge
    "uniform float zone;\n"   // resize-corner zone in pixels (0: none)
    "in vec2 uv; out vec4 o;\n"
    "void main(){\n"
    "  vec2 t = (stMatrix * vec4(uv, 0.0, 1.0)).xy;\n"
    "  vec4 c = texture(tex, t);\n"
    "  vec2 d = (vec2(uv.x, 1.0 - uv.y) - cursor.xy) * size;\n"
    "  float r = length(d);\n"
    "  if (cursor.z > 0.5 && r < 9.0) c = (r < 6.0) ? vec4(1.0) : vec4(0.1, 0.4, 1.0, 1.0);\n"
    "  float radius = uv.y > 0.5 ? radii.x : radii.y;\n"  // uv.y = 1 is the image's top
    "  vec2 q = abs(uv * size - size * 0.5) - (size * 0.5 - vec2(radius));\n"
    "  float dist = length(max(q, 0.0)) - radius;\n"
    "  float a = radius > 0.0 ? clamp(0.5 - dist, 0.0, 1.0) : 1.0;\n"
    // The resize handle: while the pointer is in a corner zone, a bright band
    // follows the rounded edge just inside that corner (the system shows an
    // icon at the corner it will resize from; this band is Betta's own).
    "  if (zone > 0.0 && cursor.z > 0.5) {\n"
    "    vec2 pc = cursor.xy * size, fp = vec2(uv.x, 1.0 - uv.y) * size;\n"
    "    vec2 k = vec2(pc.x <= zone ? 0.0 : (pc.x >= size.x - zone ? 1.0 : -1.0),\n"
    "                  pc.y <= zone ? 0.0 : (pc.y >= size.y - zone ? 1.0 : -1.0));\n"
    "    if (k.x >= 0.0 && k.y >= 0.0) {\n"
    "      vec2 corner = k * size, near = abs(fp - corner);\n"
    "      if (max(near.x, near.y) < zone * 1.6 && abs(dist + 7.0) < 2.5) c = vec4(1.0);\n"
    "    }\n"
    "  }\n"
    "  o = vec4(c.rgb * a, a);\n"
    "}\n";

static bool gl_setup(Home *h) {
    h->display = eglGetDisplay(EGL_DEFAULT_DISPLAY);
    if (!eglInitialize(h->display, NULL, NULL)) { LOGE("eglInitialize"); return false; }
    const EGLint attrs[] = {EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT_KHR, EGL_SURFACE_TYPE,
                            EGL_PBUFFER_BIT, EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8,
                            EGL_BLUE_SIZE, 8, EGL_ALPHA_SIZE, 8, EGL_NONE};
    EGLConfig config;
    EGLint n = 0;
    if (!eglChooseConfig(h->display, attrs, &config, 1, &n) || n < 1) { LOGE("eglChooseConfig"); return false; }
    const EGLint ctx[] = {EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE};
    h->context = eglCreateContext(h->display, config, EGL_NO_CONTEXT, ctx);
    const EGLint pb[] = {EGL_WIDTH, 16, EGL_HEIGHT, 16, EGL_NONE};
    h->pbuffer = eglCreatePbufferSurface(h->display, config, pb);
    if (h->context == EGL_NO_CONTEXT || !eglMakeCurrent(h->display, h->pbuffer, h->pbuffer, h->context)) {
        LOGE("EGL context");
        return false;
    }
    h->lineProgram = program(kLineVs, kLineFs);
    h->panelProgram = program(kPanelVs, kPanelFs);
    h->lineMvpLoc = glGetUniformLocation(h->lineProgram, "mvp");
    h->panelTexLoc = glGetUniformLocation(h->panelProgram, "tex");
    h->panelStLoc = glGetUniformLocation(h->panelProgram, "stMatrix");
    h->panelSizeLoc = glGetUniformLocation(h->panelProgram, "size");
    h->panelRadiiLoc = glGetUniformLocation(h->panelProgram, "radii");
    h->panelZoneLoc = glGetUniformLocation(h->panelProgram, "zone");
    h->panelCursorLoc = glGetUniformLocation(h->panelProgram, "cursor");
    glGenBuffers(1, &h->vbo);
    return true;
}

// ---- OpenXR setup -------------------------------------------------------

static bool chain_create(Home *h, Chain *c, uint32_t w, uint32_t hgt, int64_t format) {
    XrSwapchainCreateInfo ci = {XR_TYPE_SWAPCHAIN_CREATE_INFO};
    ci.usageFlags = XR_SWAPCHAIN_USAGE_COLOR_ATTACHMENT_BIT | XR_SWAPCHAIN_USAGE_SAMPLED_BIT;
    ci.format = format;
    ci.sampleCount = 1;
    ci.width = w;
    ci.height = hgt;
    ci.faceCount = 1;
    ci.arraySize = 1;
    ci.mipCount = 1;
    if (XR_FAILED(xrCreateSwapchain(h->session, &ci, &c->handle))) { LOGE("xrCreateSwapchain"); return false; }
    c->width = w;
    c->height = hgt;
    xrEnumerateSwapchainImages(c->handle, 0, &c->count, NULL);
    c->images = calloc(c->count, sizeof *c->images);
    c->fbos = calloc(c->count, sizeof *c->fbos);
    if (!c->images || !c->fbos) return false;
    for (uint32_t i = 0; i < c->count; i++) c->images[i].type = XR_TYPE_SWAPCHAIN_IMAGE_OPENGL_ES_KHR;
    xrEnumerateSwapchainImages(c->handle, c->count, &c->count,
                               (XrSwapchainImageBaseHeader *)c->images);
    glGenFramebuffers((GLsizei)c->count, c->fbos);
    for (uint32_t i = 0; i < c->count; i++) {
        glBindFramebuffer(GL_FRAMEBUFFER, c->fbos[i]);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, c->images[i].image, 0);
    }
    glBindFramebuffer(GL_FRAMEBUFFER, 0);
    return true;
}

static int64_t pick_format(Home *h) {
    uint32_t n = 0;
    xrEnumerateSwapchainFormats(h->session, 0, &n, NULL);
    int64_t *f = calloc(n ? n : 1, sizeof *f);
    if (!f) return GL_RGBA8;
    xrEnumerateSwapchainFormats(h->session, n, &n, f);
    // Plain RGBA8: the panel's pixels are already display-encoded, so an sRGB
    // target would encode them twice and wash them out.
    int64_t pick = n ? f[0] : GL_RGBA8;
    for (uint32_t i = 0; i < n; i++)
        if (f[i] == GL_RGBA8) pick = GL_RGBA8;
    free(f);
    return pick;
}

static bool actions_setup(Home *h) {
    XrActionSetCreateInfo si = {XR_TYPE_ACTION_SET_CREATE_INFO};
    strcpy(si.actionSetName, "home");
    strcpy(si.localizedActionSetName, "Home");
    if (XR_FAILED(xrCreateActionSet(h->instance, &si, &h->actions))) return false;
    xrStringToPath(h->instance, "/user/hand/left", &h->handPath[HAND_LEFT]);
    xrStringToPath(h->instance, "/user/hand/right", &h->handPath[HAND_RIGHT]);

    XrActionCreateInfo ai = {XR_TYPE_ACTION_CREATE_INFO};
    ai.countSubactionPaths = HANDS;
    ai.subactionPaths = h->handPath;
    ai.actionType = XR_ACTION_TYPE_POSE_INPUT;
    strcpy(ai.actionName, "aim");
    strcpy(ai.localizedActionName, "Aim");
    if (XR_FAILED(xrCreateAction(h->actions, &ai, &h->aimAction))) return false;
    strcpy(ai.actionName, "grip");
    strcpy(ai.localizedActionName, "Grip pose");
    if (XR_FAILED(xrCreateAction(h->actions, &ai, &h->gripAction))) return false;
    ai.actionType = XR_ACTION_TYPE_BOOLEAN_INPUT;
    strcpy(ai.actionName, "select");
    strcpy(ai.localizedActionName, "Select");
    if (XR_FAILED(xrCreateAction(h->actions, &ai, &h->selectAction))) return false;
    strcpy(ai.actionName, "back");
    strcpy(ai.localizedActionName, "Back");
    if (XR_FAILED(xrCreateAction(h->actions, &ai, &h->backAction))) return false;
    strcpy(ai.actionName, "squeeze");
    strcpy(ai.localizedActionName, "Grab");
    if (XR_FAILED(xrCreateAction(h->actions, &ai, &h->squeezeAction))) return false;
    ai.actionType = XR_ACTION_TYPE_VECTOR2F_INPUT;
    strcpy(ai.actionName, "stick");
    strcpy(ai.localizedActionName, "Scroll");
    if (XR_FAILED(xrCreateAction(h->actions, &ai, &h->stickAction))) return false;

    // Touch controllers (Quest 1), plus the generic profile so any runtime works.
    struct { const char *profile, *select; } profiles[] = {
        {"/interaction_profiles/oculus/touch_controller", "trigger/value"},
        {"/interaction_profiles/khr/simple_controller", "select/click"},
    };
    for (size_t p = 0; p < sizeof profiles / sizeof *profiles; p++) {
        XrActionSuggestedBinding b[6];
        char path[128];
        for (int hand = 0; hand < HANDS; hand++) {
            const char *side = hand == HAND_LEFT ? "left" : "right";
            snprintf(path, sizeof path, "/user/hand/%s/input/aim/pose", side);
            b[hand * 2].action = h->aimAction;
            xrStringToPath(h->instance, path, &b[hand * 2].binding);
            snprintf(path, sizeof path, "/user/hand/%s/input/%s", side, profiles[p].select);
            b[hand * 2 + 1].action = h->selectAction;
            xrStringToPath(h->instance, path, &b[hand * 2 + 1].binding);
            snprintf(path, sizeof path, "/user/hand/%s/input/grip/pose", side);
            b[4 + hand].action = h->gripAction;
            xrStringToPath(h->instance, path, &b[4 + hand].binding);
        }
        XrInteractionProfileSuggestedBinding sb = {XR_TYPE_INTERACTION_PROFILE_SUGGESTED_BINDING};
        xrStringToPath(h->instance, profiles[p].profile, &sb.interactionProfile);
        // Back: B (right) and Y (left) on Touch; the simple profile's menu button.
        XrActionSuggestedBinding all[14];
        memcpy(all, b, sizeof b);
        uint32_t count = 6;
        if (p == 0) {
            all[count].action = h->backAction;
            xrStringToPath(h->instance, "/user/hand/right/input/b/click", &all[count++].binding);
            all[count].action = h->backAction;
            xrStringToPath(h->instance, "/user/hand/left/input/y/click", &all[count++].binding);
            // The grip button grabs (as on stock: hold grip on a window to move it).
            all[count].action = h->squeezeAction;
            xrStringToPath(h->instance, "/user/hand/left/input/squeeze/value", &all[count++].binding);
            all[count].action = h->squeezeAction;
            xrStringToPath(h->instance, "/user/hand/right/input/squeeze/value", &all[count++].binding);
            // The thumbstick scrolls what the pointer is on.
            all[count].action = h->stickAction;
            xrStringToPath(h->instance, "/user/hand/left/input/thumbstick", &all[count++].binding);
            all[count].action = h->stickAction;
            xrStringToPath(h->instance, "/user/hand/right/input/thumbstick", &all[count++].binding);
        } else {
            all[count].action = h->backAction;
            xrStringToPath(h->instance, "/user/hand/left/input/menu/click", &all[count++].binding);
        }
        sb.suggestedBindings = all;
        sb.countSuggestedBindings = count;
        XrResult r = xrSuggestInteractionProfileBindings(h->instance, &sb);
        LOGI("bindings %s: xrSuggestInteractionProfileBindings result %d (0 is accepted)", profiles[p].profile, r);
    }

    for (int hand = 0; hand < HANDS; hand++) {
        XrActionSpaceCreateInfo asi = {XR_TYPE_ACTION_SPACE_CREATE_INFO};
        asi.action = h->aimAction;
        asi.subactionPath = h->handPath[hand];
        asi.poseInActionSpace.orientation.w = 1;
        if (XR_FAILED(xrCreateActionSpace(h->session, &asi, &h->aim[hand]))) return false;
        asi.action = h->gripAction;
        if (XR_FAILED(xrCreateActionSpace(h->session, &asi, &h->grip[hand]))) return false;
    }
    XrSessionActionSetsAttachInfo at = {XR_TYPE_SESSION_ACTION_SETS_ATTACH_INFO};
    at.countActionSets = 1;
    at.actionSets = &h->actions;
    return XR_SUCCEEDED(xrAttachSessionActionSets(h->session, &at));
}

static void hands_setup(Home *h);

// Where an overlay session sits among the sessions the runtime composites;
// the main session is 0 and a higher value draws over it.
#define OVERLAY_Z_ORDER 1000

static int prop_int(const char *name, int def);

static Home *home_create(JNIEnv *env, jobject activity, bool overlay) {
    Home *h = calloc(1, sizeof *h);
    if (!h) return NULL;
    h->activeHand = HAND_RIGHT;
    JavaVM *vm = NULL;
    (*env)->GetJavaVM(env, &vm);

    PFN_xrInitializeLoaderKHR initLoader = NULL;
    xrGetInstanceProcAddr(XR_NULL_HANDLE, "xrInitializeLoaderKHR", (PFN_xrVoidFunction *)&initLoader);
    if (!initLoader) { LOGE("no xrInitializeLoaderKHR"); goto fail; }
    XrLoaderInitInfoAndroidKHR li = {XR_TYPE_LOADER_INIT_INFO_ANDROID_KHR};
    li.applicationVM = vm;
    li.applicationContext = activity;
    CHECK(initLoader((const XrLoaderInitInfoBaseHeaderKHR *)&li));

    const char *ext[6] = {XR_KHR_ANDROID_CREATE_INSTANCE_EXTENSION_NAME,
                          XR_KHR_OPENGL_ES_ENABLE_EXTENSION_NAME};
    uint32_t extCount = 2;
    h->overlaySession = overlay;
    h->inputSig = ~0ULL;
    h->mainVisible = true;
    {
        // Hands only if the runtime offers both extensions.
        uint32_t n = 0;
        xrEnumerateInstanceExtensionProperties(NULL, 0, &n, NULL);
        XrExtensionProperties *props = calloc(n ? n : 1, sizeof *props);
        for (uint32_t i = 0; i < n; i++) props[i].type = XR_TYPE_EXTENSION_PROPERTIES;
        bool tracking = false, aim = false, overlayExt = false;
        if (props && XR_SUCCEEDED(xrEnumerateInstanceExtensionProperties(NULL, n, &n, props))) {
            for (uint32_t i = 0; i < n; i++) {
                if (!strcmp(props[i].extensionName, XR_EXT_HAND_TRACKING_EXTENSION_NAME)) tracking = true;
                if (!strcmp(props[i].extensionName, XR_FB_HAND_TRACKING_AIM_EXTENSION_NAME)) aim = true;
                if (!strcmp(props[i].extensionName, XR_EXTX_OVERLAY_EXTENSION_NAME)) overlayExt = true;
            }
        }
        free(props);
        h->handExts = tracking && aim;
        if (h->handExts) {
            ext[extCount++] = XR_EXT_HAND_TRACKING_EXTENSION_NAME;
            ext[extCount++] = XR_FB_HAND_TRACKING_AIM_EXTENSION_NAME;
        }
        LOGI("hand extensions: tracking %d, aim %d", tracking, aim);
        if (overlay) {
            // Never fall back to a main session: that would take focus from the app.
            if (!overlayExt) { LOGE("overlay requested but the runtime has no XR_EXTX_overlay"); goto fail; }
            ext[extCount++] = XR_EXTX_OVERLAY_EXTENSION_NAME;
        }
    }
    XrInstanceCreateInfoAndroidKHR ai = {XR_TYPE_INSTANCE_CREATE_INFO_ANDROID_KHR};
    ai.applicationVM = vm;
    ai.applicationActivity = activity;
    XrInstanceCreateInfo ci = {XR_TYPE_INSTANCE_CREATE_INFO};
    ci.next = &ai;
    strcpy(ci.applicationInfo.applicationName, "Betta Home");
    ci.applicationInfo.applicationVersion = 1;
    strcpy(ci.applicationInfo.engineName, "Betta");
    ci.applicationInfo.apiVersion = XR_MAKE_VERSION(1, 0, 34);
    ci.enabledExtensionCount = extCount;
    ci.enabledExtensionNames = ext;
    CHECK(xrCreateInstance(&ci, &h->instance));

    XrSystemGetInfo sg = {XR_TYPE_SYSTEM_GET_INFO};
    sg.formFactor = XR_FORM_FACTOR_HEAD_MOUNTED_DISPLAY;
    CHECK(xrGetSystem(h->instance, &sg, &h->system));

    PFN_xrGetOpenGLESGraphicsRequirementsKHR glReq = NULL;
    CHECK(xrGetInstanceProcAddr(h->instance, "xrGetOpenGLESGraphicsRequirementsKHR",
                                (PFN_xrVoidFunction *)&glReq));
    XrGraphicsRequirementsOpenGLESKHR req = {XR_TYPE_GRAPHICS_REQUIREMENTS_OPENGL_ES_KHR};
    CHECK(glReq(h->instance, h->system, &req));  // required before xrCreateSession

    if (!gl_setup(h)) goto fail;
    // A/B switches for finding what costs GPU time (setprop, restart Home):
    //   persist.betta.home.env 0         no dome, the plain grid
    //   persist.betta.home.overlay 0     lasers and controllers back in the room layer
    //   persist.betta.home.eyescale N    room and overlay images at N percent (25 to 100)
    //   persist.betta.home.overlayscale N  overlay image at N percent of that (25 to 100)
    int envOn = prop_int("persist.betta.home.env", 1);
    int overlayOn = prop_int("persist.betta.home.overlay", 1);
    int eyeScale = prop_int("persist.betta.home.eyescale", 100);
    int overlayScale = prop_int("persist.betta.home.overlayscale", 100);
    if (eyeScale < 25) eyeScale = 25; else if (eyeScale > 100) eyeScale = 100;
    if (overlayScale < 25) overlayScale = 25; else if (overlayScale > 100) overlayScale = 100;
    LOGI("switches: env %d overlay %d eyescale %d overlayscale %d", envOn, overlayOn, eyeScale, overlayScale);
    h->env = envOn ? env_create() : NULL;
    if (!h->env) LOGE("no environment; drawing the plain grid");

    XrGraphicsBindingOpenGLESAndroidKHR gb = {XR_TYPE_GRAPHICS_BINDING_OPENGL_ES_ANDROID_KHR};
    gb.display = h->display;
    gb.context = h->context;
    EGLint configId = 0;
    eglQueryContext(h->display, h->context, EGL_CONFIG_ID, &configId);
    EGLint cattr[] = {EGL_CONFIG_ID, configId, EGL_NONE};
    EGLint n = 0;
    eglChooseConfig(h->display, cattr, &gb.config, 1, &n);
    XrSessionCreateInfoOverlayEXTX oi = {XR_TYPE_SESSION_CREATE_INFO_OVERLAY_EXTX};
    oi.sessionLayersPlacement = OVERLAY_Z_ORDER;
    if (overlay) gb.next = &oi;
    XrSessionCreateInfo sci = {XR_TYPE_SESSION_CREATE_INFO};
    sci.next = &gb;
    sci.systemId = h->system;
    CHECK(xrCreateSession(h->instance, &sci, &h->session));

    // LOCAL first, with the floor a fixed eye height below the head: Monado
    // on the Quest 1 has no floor, and its STAGE space put the user's eyes at
    // floor level (isaac, 12-15). recenter() moves LOCAL to the head. STAGE
    // is only the fallback.
    XrReferenceSpaceCreateInfo rs = {XR_TYPE_REFERENCE_SPACE_CREATE_INFO};
    rs.poseInReferenceSpace.orientation.w = 1;
    rs.referenceSpaceType = XR_REFERENCE_SPACE_TYPE_LOCAL;
    if (XR_SUCCEEDED(xrCreateReferenceSpace(h->session, &rs, &h->base)) &&
        XR_SUCCEEDED(xrCreateReferenceSpace(h->session, &rs, &h->space))) {
        h->stage = false;
    } else {
        rs.referenceSpaceType = XR_REFERENCE_SPACE_TYPE_STAGE;
        CHECK(xrCreateReferenceSpace(h->session, &rs, &h->space));
        h->stage = true;
    }
    LOGI("reference space %s", h->stage ? "STAGE" : "LOCAL");
    rs.referenceSpaceType = XR_REFERENCE_SPACE_TYPE_VIEW;
    if (XR_FAILED(xrCreateReferenceSpace(h->session, &rs, &h->view))) h->view = XR_NULL_HANDLE;
    // STAGE beside the drawing space: Monado keeps the floor and boundary
    // Betta sets in STAGE coordinates (docs/PLAYSPACE-LINEAGE.md), so the
    // Guardian setup reads the controllers there. Drawing stays in LOCAL.
    rs.referenceSpaceType = XR_REFERENCE_SPACE_TYPE_STAGE;
    if (XR_FAILED(xrCreateReferenceSpace(h->session, &rs, &h->stageSpace))) h->stageSpace = XR_NULL_HANDLE;

    if (!actions_setup(h)) { LOGE("actions"); goto fail; }
    hands_setup(h);

    for (int i = 0; i < 2; i++) h->configViews[i].type = XR_TYPE_VIEW_CONFIGURATION_VIEW;
    CHECK(xrEnumerateViewConfigurationViews(h->instance, h->system,
                                            XR_VIEW_CONFIGURATION_TYPE_PRIMARY_STEREO, 2,
                                            &h->viewCount, h->configViews));
    h->format = pick_format(h);
    h->hitPanel = -1;
    // Both eyes share one swapchain, side by side (each eye its own imageRect),
    // and so do the overlay's two views. Every acquire, wait and release is a
    // call into Monado's service; one image per layer instead of one per eye
    // halves them.
    if (h->viewCount < 1) goto fail;
    h->eyeW = h->configViews[0].recommendedImageRectWidth * (uint32_t)eyeScale / 100;
    h->eyeH = h->configViews[0].recommendedImageRectHeight * (uint32_t)eyeScale / 100;
    if (!chain_create(h, &h->eye[0], h->eyeW * h->viewCount, h->eyeH, h->format)) goto fail;
    h->overW = h->eyeW * (uint32_t)overlayScale / 100;
    h->overH = h->eyeH * (uint32_t)overlayScale / 100;
    if (overlayOn && !chain_create(h, &h->overlay[0], h->overW * h->viewCount, h->overH, h->format))
        LOGE("overlay chain failed: lasers draw with the room");
    LOGI("ready: %u views %ux%u each in one %ux%u swapchain, format 0x%llx", h->viewCount, h->eyeW,
         h->eyeH, h->eye[0].width, h->eye[0].height, (long long)h->format);
    return h;
fail:
    // The process ends when the activity finishes; the runtime cleans up
    // after it. Only the instance is destroyed here, which frees the rest.
    if (h->instance) xrDestroyInstance(h->instance);
    free(h);
    return NULL;
}

// ---- hands --------------------------------------------------------------

// Two hand trackers, if the runtime has the extensions and the system says it
// tracks hands. Any failure just leaves Home on controllers.
static void hands_setup(Home *h) {
    if (!h->handExts) return;
    XrSystemHandTrackingPropertiesEXT ht = {XR_TYPE_SYSTEM_HAND_TRACKING_PROPERTIES_EXT};
    XrSystemProperties sp = {XR_TYPE_SYSTEM_PROPERTIES};
    sp.next = &ht;
    if (XR_FAILED(xrGetSystemProperties(h->instance, h->system, &sp)) || !ht.supportsHandTracking) {
        LOGI("hands: system doesn't track hands");
        return;
    }
    xrGetInstanceProcAddr(h->instance, "xrCreateHandTrackerEXT", (PFN_xrVoidFunction *)&h->createHandTracker);
    xrGetInstanceProcAddr(h->instance, "xrLocateHandJointsEXT", (PFN_xrVoidFunction *)&h->locateHandJoints);
    if (!h->createHandTracker || !h->locateHandJoints) return;
    for (int hand = 0; hand < HANDS; hand++) {
        XrHandTrackerCreateInfoEXT ci = {XR_TYPE_HAND_TRACKER_CREATE_INFO_EXT};
        ci.hand = hand == HAND_LEFT ? XR_HAND_LEFT_EXT : XR_HAND_RIGHT_EXT;
        ci.handJointSet = XR_HAND_JOINT_SET_DEFAULT_EXT;
        XrResult r = h->createHandTracker(h->session, &ci, &h->hand[hand]);
        if (XR_FAILED(r)) { LOGE("hand tracker %d: %d", hand, r); h->hand[hand] = XR_NULL_HANDLE; }
    }
    LOGI("hands: trackers ready");
}

// A tracked hand's pointing ray and pinch, from the system's aim state.
// False when the hand isn't tracked (or the runtime gives no valid aim).
static bool hand_aim(Home *h, int hand, XrTime time, XrPosef *aim, bool *pinch, bool *menu) {
    if (h->hand[hand] == XR_NULL_HANDLE) return false;
    XrHandJointLocationEXT joints[XR_HAND_JOINT_COUNT_EXT];
    XrHandTrackingAimStateFB aimState = {XR_TYPE_HAND_TRACKING_AIM_STATE_FB};
    XrHandJointLocationsEXT locs = {XR_TYPE_HAND_JOINT_LOCATIONS_EXT};
    locs.next = &aimState;
    locs.jointCount = XR_HAND_JOINT_COUNT_EXT;
    locs.jointLocations = joints;
    XrHandJointsLocateInfoEXT li = {XR_TYPE_HAND_JOINTS_LOCATE_INFO_EXT};
    li.baseSpace = h->space;
    li.time = time;
    if (XR_FAILED(h->locateHandJoints(h->hand[hand], &li, &locs)) || !locs.isActive) return false;
    if (!(aimState.status & XR_HAND_TRACKING_AIM_VALID_BIT_FB)) return false;
    *aim = aimState.aimPose;
    *pinch = (aimState.status & XR_HAND_TRACKING_AIM_INDEX_PINCHING_BIT_FB) != 0;
    *menu = (aimState.status & XR_HAND_TRACKING_AIM_MENU_PRESSED_BIT_FB) != 0;
    return true;
}

// ---- per frame ----------------------------------------------------------

// One line whenever the input picture changes (not every frame), so a
// capture shows why a controller is or is not drawn. Per hand: the ray's
// source (C controller pose, H tracked hand, G head gaze, - none), the raw
// location flags of the aim and grip poses (0xf = position and orientation
// valid and tracked; 0 = the runtime gives no pose), and whether the select
// action is bound to a device (act). A controller model needs a valid grip;
// a laser needs a valid aim. ovl says whether the overlay layer that carries
// them exists (0: they draw in the room layer instead).
static void log_input(Home *h, const XrSpaceLocationFlags *aimFlags,
                      const XrSpaceLocationFlags *gripFlags, const bool *selActive,
                      const char *source) {
    unsigned long long sig = 0;
    for (int hand = 0; hand < HANDS; hand++)
        sig = sig << 24 | (unsigned long long)(aimFlags[hand] & 0xf) << 16 |
              (unsigned long long)(gripFlags[hand] & 0xf) << 8 |
              (unsigned long long)selActive[hand] << 7 | (unsigned char)source[hand];
    sig = sig << 1 | (h->overlay[0].handle != XR_NULL_HANDLE);
    if (sig == h->inputSig) return;
    h->inputSig = sig;
    LOGI("input: left %c aim 0x%x grip 0x%x act %d | right %c aim 0x%x grip 0x%x act %d | ovl %d",
         source[HAND_LEFT], (unsigned)aimFlags[HAND_LEFT], (unsigned)gripFlags[HAND_LEFT],
         (int)selActive[HAND_LEFT], source[HAND_RIGHT], (unsigned)aimFlags[HAND_RIGHT],
         (unsigned)gripFlags[HAND_RIGHT], (int)selActive[HAND_RIGHT],
         h->overlay[0].handle != XR_NULL_HANDLE);
}

// Logs the interaction profile the runtime picked for each hand (empty
// name: none bound). Called once the session is focused and whenever the
// runtime says the profile changed.
static void log_profiles(Home *h, const char *why) {
    for (int hand = 0; hand < HANDS; hand++) {
        XrInteractionProfileState ps = {XR_TYPE_INTERACTION_PROFILE_STATE};
        XrResult r = xrGetCurrentInteractionProfile(h->session, h->handPath[hand], &ps);
        char name[XR_MAX_PATH_LENGTH] = "";
        uint32_t n = 0;
        if (XR_SUCCEEDED(r) && ps.interactionProfile != XR_NULL_PATH)
            xrPathToString(h->instance, ps.interactionProfile, sizeof name, &n, name);
        LOGI("interaction profile (%s) %s: result %d, '%s'", why,
             hand == HAND_LEFT ? "left" : "right", r, name);
    }
}

// Puts the room's origin at the head's place and facing (position and yaw
// only, so the floor stays level), so the user is at the centre looking at
// the panel. Needs the LOCAL space; a no-op on STAGE.
static void recenter(Home *h, XrTime time) {
    if (h->stage || h->base == XR_NULL_HANDLE || h->view == XR_NULL_HANDLE) return;
    XrSpaceLocation loc = {XR_TYPE_SPACE_LOCATION};
    if (XR_FAILED(xrLocateSpace(h->view, h->base, time, &loc)) ||
        !(loc.locationFlags & XR_SPACE_LOCATION_POSITION_VALID_BIT) ||
        !(loc.locationFlags & XR_SPACE_LOCATION_ORIENTATION_VALID_BIT)) {
        LOGI("recenter: head pose not valid yet");
        h->wantRecenter = true;  // try again next frame
        return;
    }
    XrVector3f f = qrot(loc.pose.orientation, (XrVector3f){0, 0, -1});
    float yaw = atan2f(-f.x, -f.z);
    XrReferenceSpaceCreateInfo rs = {XR_TYPE_REFERENCE_SPACE_CREATE_INFO};
    rs.referenceSpaceType = XR_REFERENCE_SPACE_TYPE_LOCAL;
    rs.poseInReferenceSpace.position = loc.pose.position;
    rs.poseInReferenceSpace.orientation = (XrQuaternionf){0, sinf(yaw / 2), 0, cosf(yaw / 2)};
    XrSpace fresh;
    if (XR_FAILED(xrCreateReferenceSpace(h->session, &rs, &fresh))) { LOGE("recenter: create space"); return; }
    xrDestroySpace(h->space);
    h->space = fresh;
    LOGI("recenter: head at %.2f %.2f %.2f, yaw %.0f deg", loc.pose.position.x, loc.pose.position.y,
         loc.pose.position.z, yaw * 57.29578f);
}

static void poll_events(Home *h) {
    XrEventDataBuffer ev = {XR_TYPE_EVENT_DATA_BUFFER};
    while (xrPollEvent(h->instance, &ev) == XR_SUCCESS) {
        if (ev.type == XR_TYPE_EVENT_DATA_SESSION_STATE_CHANGED) {
            const XrEventDataSessionStateChanged *s = (const void *)&ev;
            h->state = s->state;
            {
                static const char *const names[] = {"UNKNOWN", "IDLE", "READY", "SYNCHRONIZED", "VISIBLE",
                                                    "FOCUSED", "STOPPING", "LOSS_PENDING", "EXITING"};
                LOGI("session state %d %s%s", h->state,
                     (unsigned)h->state < 9 ? names[h->state] : "?",
                     h->state == XR_SESSION_STATE_SYNCHRONIZED && h->running
                         ? " (another client has the focus: Home keeps its session, not drawn)" : "");
            }
            if (h->state == XR_SESSION_STATE_FOCUSED) h->wantRecenter = true;
            if (h->state == XR_SESSION_STATE_FOCUSED) log_profiles(h, "focused");
            if (h->state == XR_SESSION_STATE_READY) {
                XrSessionBeginInfo bi = {XR_TYPE_SESSION_BEGIN_INFO};
                bi.primaryViewConfigurationType = XR_VIEW_CONFIGURATION_TYPE_PRIMARY_STEREO;
                h->running = XR_SUCCEEDED(xrBeginSession(h->session, &bi));
            } else if (h->state == XR_SESSION_STATE_STOPPING) {
                xrEndSession(h->session);
                h->running = false;
            } else if (h->state == XR_SESSION_STATE_EXITING ||
                       h->state == XR_SESSION_STATE_LOSS_PENDING) {
                h->quit = true;
            }
        } else if (ev.type == XR_TYPE_EVENT_DATA_MAIN_SESSION_VISIBILITY_CHANGED_EXTX) {
            const XrEventDataMainSessionVisibilityChangedEXTX *v = (const void *)&ev;
            h->mainVisible = v->visible;
            LOGI("main session visible: %d", (int)v->visible);
        } else if (ev.type == XR_TYPE_EVENT_DATA_REFERENCE_SPACE_CHANGE_PENDING) {
            // The runtime moved its origin (Monado's own recenter, the held Oculus button).
            // Home's space is LOCAL plus the head offset taken at the last recenter, so the
            // old offset would now land on top of the runtime's new one and the panels end
            // up off to one side. Take the head pose again against the moved LOCAL.
            const XrEventDataReferenceSpaceChangePending *c = (const void *)&ev;
            LOGI("runtime recentered (space type %d): recentering Home to the head", (int)c->referenceSpaceType);
            h->wantRecenter = true;
        } else if (ev.type == XR_TYPE_EVENT_DATA_INTERACTION_PROFILE_CHANGED) {
            log_profiles(h, "changed");
        } else if (ev.type == XR_TYPE_EVENT_DATA_INSTANCE_LOSS_PENDING) {
            h->quit = true;
        }
        ev = (XrEventDataBuffer){XR_TYPE_EVENT_DATA_BUFFER};
    }
}

static XrQuaternionf qconj(XrQuaternionf q) { return (XrQuaternionf){-q.x, -q.y, -q.z, q.w}; }

// A panel's orientation: yaw about up, then its own pitch about its x axis (yaw * pitch).
static XrQuaternionf panel_orientation(float yaw, float pitch) {
    float cy = cosf(yaw / 2), sy = sinf(yaw / 2), cp = cosf(pitch / 2), sp = sinf(pitch / 2);
    return (XrQuaternionf){cy * sp, sy * cp, -sy * sp, cy * cp};
}

// Ray from a hand's aim pose against every panel; the nearest hit wins.
// Each panel faces +z in its own frame. Returns the panel's index or -1.
// The test is wm_hit_handle (front only, as this code always did) over a
// 100 m segment, the length every VrShell pointer ray has; the winner is
// wm_pick_best over the hits' nearness scores (wm/wm_input.h).
static int ray_panels(Home *h, XrPosef aim, float *u, float *v, XrVector3f *hitPoint) {
    WmVec3 start, dir;
    WmPose aimPose = {{aim.orientation.x, aim.orientation.y, aim.orientation.z, aim.orientation.w},
                      {aim.position.x, aim.position.y, aim.position.z}};
    wm_ray_from_pose(aimPose, &start, &dir);
    float scores[MAX_PANELS], us[MAX_PANELS], vs[MAX_PANELS];
    WmVec3 hits[MAX_PANELS];
    int index[MAX_PANELS], n = 0;               // the panels that were hit
    for (int i = 0; i < MAX_PANELS; i++) {
        Panel *p = &h->panels[i];
        if (!p->used || p->hidden || p->passive) continue;
        WmPresentation pr = {WM_SHAPE_FLAT,
                             {{p->pose.orientation.x, p->pose.orientation.y,
                               p->pose.orientation.z, p->pose.orientation.w},
                              {p->pose.position.x, p->pose.position.y, p->pose.position.z}},
                             2.0f, p->widthM, p->heightM, 0.0f};
        if (!wm_hit_handle(&pr, start, dir, WM_RAY_MAX_DIST, &us[n], &vs[n], &hits[n])) continue;
        float dx = hits[n].x - start.x, dy = hits[n].y - start.y, dz = hits[n].z - start.z;
        scores[n] = wm_hit_score(sqrtf(dx * dx + dy * dy + dz * dz));
        index[n++] = i;
    }
    int k = wm_pick_best(scores, n);
    if (k < 0) return -1;
    *u = us[k];
    *v = vs[k];
    *hitPoint = (XrVector3f){hits[k].x, hits[k].y, hits[k].z};
    return index[k];
}

static int panel_add(Home *h, uint32_t wPx, uint32_t hPx, float widthM, XrVector3f pos, float yaw) {
    for (int i = 0; i < MAX_PANELS; i++) {
        Panel *p = &h->panels[i];
        if (p->used) continue;
        memset(p, 0, sizeof *p);
        if (!chain_create(h, &p->chain, wPx, hPx, h->format)) return -1;
        glGenTextures(1, &p->texture);
        glBindTexture(GL_TEXTURE_EXTERNAL_OES, p->texture);
        glTexParameteri(GL_TEXTURE_EXTERNAL_OES, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_EXTERNAL_OES, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_EXTERNAL_OES, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_EXTERNAL_OES, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        p->widthM = widthM;
        p->heightM = widthM * (float)hPx / (float)wPx;
        // Panels are given relative to a standing user's eyes; LOCAL space
        // has its origin at the head, so drop them by a guessed eye height.
        if (!h->stage) pos.y -= 1.6f;
        p->pose.position = pos;
        p->pose.orientation = panel_orientation(yaw, 0.0f);
        p->used = true;
        p->drawn = false;
        p->rTop = p->rBottom = 20.0f;   // stock's "all 20" until the panel says otherwise
        p->handleZone = 0.0f;
        LOGI("panel %d: %ux%u px, %.2f m wide", i, wPx, hPx, widthM);
        return i;
    }
    LOGE("no free panel");
    return -1;
}

static void chain_destroy(Chain *c) {
    if (c->fbos) glDeleteFramebuffers((GLsizei)c->count, c->fbos);
    if (c->handle) xrDestroySwapchain(c->handle);
    free(c->images);
    free(c->fbos);
    memset(c, 0, sizeof *c);
}

static void panel_remove(Home *h, int i) {
    if (i < 0 || i >= MAX_PANELS || !h->panels[i].used) return;
    Panel *p = &h->panels[i];
    chain_destroy(&p->chain);
    glDeleteTextures(1, &p->texture);
    memset(p, 0, sizeof *p);
    if (h->hitPanel == i) h->hitPanel = -1;
}

static float wrap_angle(float a) {
    while (a > (float)M_PI) a -= 2.0f * (float)M_PI;
    while (a < -(float)M_PI) a += 2.0f * (float)M_PI;
    return a;
}

// Puts a panel at yaw/distance/height (standing-user metres, as panel_add takes them).
static void panel_place(Home *h, Panel *p, float yaw, float dist, float y) {
    p->pose.position = (XrVector3f){-sinf(yaw) * dist, y - (h->stage ? 0.0f : 1.6f), -cosf(yaw) * dist};
    p->pose.orientation = panel_orientation(yaw, p->pitch);
}

// Where the ray meets a panel's plane, anywhere on it. False if it points away.
static bool ray_plane(Panel *p, XrPosef aim, XrVector3f *out) {
    XrVector3f d = qrot(aim.orientation, (XrVector3f){0, 0, -1});
    XrQuaternionf inv = qconj(p->pose.orientation);
    XrVector3f rel = {aim.position.x - p->pose.position.x, aim.position.y - p->pose.position.y,
                      aim.position.z - p->pose.position.z};
    XrVector3f o = qrot(inv, rel), dl = qrot(inv, d);
    if (dl.z > -1e-4f) return false;
    float t = -o.z / dl.z;
    if (t <= 0) return false;
    *out = (XrVector3f){aim.position.x + d.x * t, aim.position.y + d.y * t, aim.position.z + d.z * t};
    return true;
}

// Moves the dragged window and its bar to follow the pointer's hit point (app space).
static void drag_update(Home *h, XrVector3f hit) {
    Panel *w = &h->panels[h->drag.win], *b = &h->panels[h->drag.bar];
    float hy = atan2f(-hit.x, -hit.z);
    float hitY = hit.y + (h->stage ? 0.0f : 1.6f);
    if (!h->drag.resize) {
        h->drag.yaw = h->drag.yaw0 + wrap_angle(hy - h->drag.hitYaw0);
        float y = h->drag.y0 + (hitY - h->drag.hitY0);
        h->drag.y = y < 0.3f ? 0.3f : (y > 2.6f ? 2.6f : y);
    } else {
        // Dragging a right-hand handle to the right, or a left-hand one to the left,
        // widens the window on both sides of its centre (yaw grows to the left).
        float grown = -h->drag.side * wrap_angle(hy - h->drag.hitYaw0) * 180.0f / (float)M_PI * 2.0f;
        float s = (h->drag.widthDeg0 + grown) / h->drag.widthDeg0;
        h->drag.scale = s < h->drag.lo ? h->drag.lo : (s > h->drag.hi ? h->drag.hi : s);
        h->drag.widthM = h->drag.widthM0 * h->drag.scale;
    }
    w->widthM = h->drag.widthM;
    w->heightM = w->widthM * (float)w->chain.height / (float)w->chain.width;
    if (h->drag.resize) {   // a move keeps sizes (the bar's grab handle is narrower than the bar)
        b->widthM = w->widthM;
        b->heightM = b->widthM * (float)b->chain.height / (float)b->chain.width;
    }
    // Joined (a control bar), or barGap below (the universal bar's grab handle), as HomeRenderer.placeBar.
    float by = h->drag.y - w->heightM / 2.0f - b->heightM / 2.0f - b->barGap;
    panel_place(h, w, h->drag.yaw, h->drag.dist, h->drag.y);
    panel_place(h, b, h->drag.yaw, h->drag.dist, by);
}

typedef struct { float x, y, z, r, g, b, a; } Vertex;

// A line from a to b, both in a controller's own frame, moved to the world.
static int ctl_line(Vertex *out, int n, XrPosef p, XrVector3f a, XrVector3f b,
                    float r, float g, float bl, float al) {
    XrVector3f wa = qrot(p.orientation, a), wb = qrot(p.orientation, b);
    out[n++] = (Vertex){p.position.x + wa.x, p.position.y + wa.y, p.position.z + wa.z, r, g, bl, al};
    out[n++] = (Vertex){p.position.x + wb.x, p.position.y + wb.y, p.position.z + wb.z, r, g, bl, al};
    return n;
}

// Betta's own controller outline in the grip pose's frame (metres): a
// handle along z, a tracking ring at the front, and small axes at the
// grip point. Drawn as lines; the shape is simple and made for Betta, not
// copied from any controller model. The proportions are approximate and
// not yet checked against the real controller in the headset.
#define CTL_VERTS 54  // vertices per controller: 12 box edges, 12 ring segments, 3 axes, 2 each
static int build_controller(Vertex *out, int n, XrPosef p, float r, float g, float b) {
    const float hw = 0.016f, hl0 = -0.02f, hl1 = 0.085f;  // half width; handle from -z (front) to +z
    XrVector3f c[8];
    for (int i = 0; i < 8; i++)
        c[i] = (XrVector3f){(i & 1 ? hw : -hw), (i & 2 ? hw : -hw), (i & 4 ? hl1 : hl0)};
    static const int edges[12][2] = {{0, 1}, {2, 3}, {4, 5}, {6, 7}, {0, 2}, {1, 3}, {4, 6}, {5, 7},
                                     {0, 4}, {1, 5}, {2, 6}, {3, 7}};
    for (int e = 0; e < 12; e++) n = ctl_line(out, n, p, c[edges[e][0]], c[edges[e][1]], r, g, b, 0.9f);
    // The ring: a circle of 12 segments above the handle's front, tilted back.
    const int seg = 12;
    const float rad = 0.045f, cy = 0.04f, cz = -0.03f;
    for (int i = 0; i < seg; i++) {
        float a0 = 6.2831853f * i / seg, a1 = 6.2831853f * (i + 1) / seg;
        n = ctl_line(out, n, p, (XrVector3f){cosf(a0) * rad, cy + sinf(a0) * rad * 0.5f, cz + sinf(a0) * rad * 0.5f},
                     (XrVector3f){cosf(a1) * rad, cy + sinf(a1) * rad * 0.5f, cz + sinf(a1) * rad * 0.5f},
                     r, g, b, 0.9f);
    }
    // Axes at the grip point: x red, y green, z blue, 3 cm.
    n = ctl_line(out, n, p, (XrVector3f){0, 0, 0}, (XrVector3f){0.03f, 0, 0}, 1, 0.3f, 0.3f, 1);
    n = ctl_line(out, n, p, (XrVector3f){0, 0, 0}, (XrVector3f){0, 0.03f, 0}, 0.3f, 1, 0.3f, 1);
    n = ctl_line(out, n, p, (XrVector3f){0, 0, 0}, (XrVector3f){0, 0, 0.03f}, 0.3f, 0.5f, 1, 1);
    return n;
}

// Fills the room's lines first (the grid), then the overlay's (lasers, controllers);
// *roomCount is where the overlay's start.
// The recenter ring, in front of the head, in the overlay layer: while the Oculus
// button is held (Monado's hold-to-recenter) a faint full circle with a bright
// arc that fills clockwise from the top as the hold goes 0..1; when a recenter
// completes, the ring closes in and fades for RING_DONE_NS. Betta's own drawing.
#define RING_SEGS 48
#define RING_DONE_NS 400000000LL
static int build_recenter_ring(Home *h, Vertex *out, int n, int max, XrTime time) {
    float hold = h->recenterHold;
    float doneT = h->recenterDoneAt ? (float)(time - h->recenterDoneAt) / RING_DONE_NS : 2.0f;
    bool done = doneT >= 0 && doneT < 1;
    if (hold <= 0.001f && !done) return n;
    if (h->view == XR_NULL_HANDLE || n + RING_SEGS * 4 > max) return n;
    XrSpaceLocation loc = {XR_TYPE_SPACE_LOCATION};
    if (XR_FAILED(xrLocateSpace(h->view, h->space, time, &loc)) ||
        !(loc.locationFlags & XR_SPACE_LOCATION_ORIENTATION_VALID_BIT)) return n;
    const float dist = 1.0f;
    float radius = done ? 0.08f * (1.0f - 0.6f * doneT) : 0.08f;
    float fade = done ? 1.0f - doneT : 1.0f;
    for (int i = 0; i < RING_SEGS; i++) {
        float a0 = (float)i / RING_SEGS, a1 = (float)(i + 1) / RING_SEGS;
        bool lit = done || a1 <= hold + 1e-4f;
        float alpha = (lit ? 0.95f : 0.25f) * fade;
        float t0 = a0 * 2 * (float)M_PI, t1 = a1 * 2 * (float)M_PI;
        // From the top, clockwise as the user sees it (x right, y up, view looks down -z).
        XrVector3f p0 = {sinf(t0) * radius, cosf(t0) * radius, -dist};
        XrVector3f p1 = {sinf(t1) * radius, cosf(t1) * radius, -dist};
        XrVector3f w0 = qrot(loc.pose.orientation, p0), w1 = qrot(loc.pose.orientation, p1);
        XrVector3f o = loc.pose.position;
        out[n++] = (Vertex){o.x + w0.x, o.y + w0.y, o.z + w0.z, 1.0f, 1.0f, 1.0f, alpha};
        out[n++] = (Vertex){o.x + w1.x, o.y + w1.y, o.z + w1.z, 1.0f, 1.0f, 1.0f, alpha};
    }
    return n;
}

static int build_lines(Home *h, Vertex *out, int max, int *roomCount, const XrPosef *aim,
                       const bool *aimValid, XrVector3f hitPoint, const XrPosef *grip,
                       const bool *gripValid) {
    int n = 0;
    float floorY = h->stage ? 0.0f : -1.6f;
    // A floor grid, 10 m square, every 50 cm: only when there is no environment.
    for (int i = -10; i <= 10 && !h->env && n + 4 <= max; i++) {
        float k = i * 0.5f, a = i == 0 ? 0.6f : 0.25f;
        out[n++] = (Vertex){k, floorY, -5, 0.3f, 0.5f, 0.9f, a};
        out[n++] = (Vertex){k, floorY, 5, 0.3f, 0.5f, 0.9f, a};
        out[n++] = (Vertex){-5, floorY, k, 0.3f, 0.5f, 0.9f, a};
        out[n++] = (Vertex){5, floorY, k, 0.3f, 0.5f, 0.9f, a};
    }
    *roomCount = n;
    // The play-area boundary, in the overlay part so it shows over a game too:
    // a line on the floor and a fainter one 1 m up, in cyan. Always shown for
    // now; fading it in only near the edge (guardian-boundary spec's wall
    // radii) comes once it has been seen on a headset.
    if (h->boundaryN >= 3 && h->stageInSpaceValid && n + 4 * h->boundaryN <= max) {
        for (int i = 0; i < h->boundaryN; i++) {
            int j = (i + 1) % h->boundaryN;
            for (int level = 0; level < 2; level++) {
                float y = level ? 1.0f : 0.0f, a = level ? 0.35f : 0.8f;
                XrVector3f pa = qrot(h->stageInSpace.orientation, (XrVector3f){h->boundary[2 * i], y, h->boundary[2 * i + 1]});
                XrVector3f pb = qrot(h->stageInSpace.orientation, (XrVector3f){h->boundary[2 * j], y, h->boundary[2 * j + 1]});
                XrVector3f o = h->stageInSpace.position;
                out[n++] = (Vertex){o.x + pa.x, o.y + pa.y, o.z + pa.z, 0.2f, 0.9f, 1.0f, a};
                out[n++] = (Vertex){o.x + pb.x, o.y + pb.y, o.z + pb.z, 0.2f, 0.9f, 1.0f, a};
            }
        }
    }
    // The laser from each tracked hand; the active one is brighter and stops at the panel.
    for (int hand = 0; hand < HANDS && n + 2 <= max; hand++) {
        if (!aimValid[hand]) continue;
        XrVector3f o = aim[hand].position;
        XrVector3f d = qrot(aim[hand].orientation, (XrVector3f){0, 0, -1});
        bool active = hand == h->activeHand;
        XrVector3f e = (active && h->hitPanel >= 0) ? hitPoint
                                          : (XrVector3f){o.x + d.x * 3, o.y + d.y * 3, o.z + d.z * 3};
        float a = active ? 0.9f : 0.3f;
        // A pulled trigger turns the laser white so a press shows even when nothing is hit.
        float cr = h->selectDown[hand] ? 1.0f : 0.6f, cg = h->selectDown[hand] ? 1.0f : 0.8f;
        out[n++] = (Vertex){o.x, o.y, o.z, cr, cg, 1.0f, a};
        out[n++] = (Vertex){e.x, e.y, e.z, cr, cg, 1.0f, a * 0.4f};
    }
    for (int hand = 0; hand < HANDS && n + CTL_VERTS <= max; hand++) {
        if (!gripValid[hand]) continue;
        // White while that hand's trigger is pulled; otherwise blue (left) or amber (right).
        if (h->selectDown[hand]) n = build_controller(out, n, grip[hand], 1.0f, 1.0f, 1.0f);
        else n = hand == HAND_LEFT ? build_controller(out, n, grip[hand], 0.5f, 0.9f, 1.0f)
                                   : build_controller(out, n, grip[hand], 1.0f, 0.8f, 0.5f);
    }
    return build_recenter_ring(h, out, n, max, h->frameTime);
}

// ---- Where the frame's time goes ---------------------------------------------
// Milliseconds per step, logged once a second as average and worst over the
// second ("prof"). wait = xrWaitFrame (pacing, not work); acquire = waiting for
// a swapchain image (a GPU or compositor stall shows here); the rest is the
// app's own work between xrBeginFrame and xrEndFrame.
enum { P_WAIT, P_INPUT, P_LOCATE, P_ROOM, P_PANELS, P_OVERLAY, P_END, P_ACQUIRE, P_WORK, P_COUNT };
static const char *const prof_names[P_COUNT] = {"wait", "input", "locate", "room", "panels",
                                                "overlay", "end", "acquire", "work"};
static struct { double sum[P_COUNT], max[P_COUNT]; int frames; double since; } prof;

// An integer system property, or def when it is unset or not a number. For the
// A/B switches below: adb shell setprop persist.betta.home.X N, then restart Home.
static int prop_int(const char *name, int def) {
    char v[PROP_VALUE_MAX] = "";
    if (__system_property_get(name, v) <= 0) return def;
    char *end;
    long n = strtol(v, &end, 10);
    return end == v ? def : (int)n;
}

// GPU time per pass (EXT_disjoint_timer_query), so a capture shows which pass a
// GPU regression is in: the CPU "prof" times above only say how long the calls
// took to queue. Queries are read GQ_RING frames later, so nothing waits on the
// GPU. Also counts panel redraws and the pixels they wrote. One "prof gpu" line
// per "prof" line; "gpu n/a" when the driver has no timer queries.
#ifndef GL_TIME_ELAPSED_EXT
#define GL_TIME_ELAPSED_EXT 0x88BF
#endif
#ifndef GL_GPU_DISJOINT_EXT
#define GL_GPU_DISJOINT_EXT 0x8FBB
#endif
enum { G_ROOM, G_PANELS, G_OVERLAY, G_COUNT };
static const char *const gq_names[G_COUNT] = {"room", "panels", "overlay"};
#define GQ_RING 4
static struct {
    int state;                         // 0 not checked, 1 available, -1 none
    GLuint q[GQ_RING][G_COUNT];
    bool pending[GQ_RING][G_COUNT];
    int slot;
    double sum[G_COUNT], max[G_COUNT];
    int samples[G_COUNT];
    int redraws;                       // panel copies since the last line
    double mpx;                        // megapixels those copies wrote
} gq;

static void gq_init(void) {
    const char *ext = (const char *)glGetString(GL_EXTENSIONS);
    if (!ext || !strstr(ext, "GL_EXT_disjoint_timer_query")) { gq.state = -1; return; }
    glGenQueries(GQ_RING * G_COUNT, &gq.q[0][0]);
    gq.state = 1;
}

// Collects this slot's result from GQ_RING frames ago, if the GPU has it.
static void gq_collect(int k) {
    if (!gq.pending[gq.slot][k]) return;
    GLuint avail = 0;
    glGetQueryObjectuiv(gq.q[gq.slot][k], GL_QUERY_RESULT_AVAILABLE, &avail);
    if (!avail) return;   // still running: drop it rather than stall
    GLuint ns = 0;
    glGetQueryObjectuiv(gq.q[gq.slot][k], GL_QUERY_RESULT, &ns);
    gq.pending[gq.slot][k] = false;
    double ms = ns / 1e6;
    gq.sum[k] += ms;
    if (ms > gq.max[k]) gq.max[k] = ms;
    gq.samples[k]++;
}

static void gq_begin(int k) {
    if (gq.state == 0) gq_init();
    if (gq.state < 0) return;
    gq_collect(k);
    gq.pending[gq.slot][k] = false;
    glBeginQuery(GL_TIME_ELAPSED_EXT, gq.q[gq.slot][k]);
}

static void gq_end(int k) {
    if (gq.state < 0) return;
    glEndQuery(GL_TIME_ELAPSED_EXT);
    gq.pending[gq.slot][k] = true;
}

static void gq_frame_done(void) {
    if (gq.state > 0) gq.slot = (gq.slot + 1) % GQ_RING;
}

static void gq_log(int frames) {
    char line[256];
    int n = snprintf(line, sizeof line, "prof gpu:");
    if (gq.state < 0) {
        n += snprintf(line + n, sizeof line - (size_t)n, " n/a");
    } else {
        GLint disjoint = 0;
        glGetIntegerv(GL_GPU_DISJOINT_EXT, &disjoint);   // clocks changed: this second's numbers are suspect
        for (int k = 0; k < G_COUNT && n < (int)sizeof line; k++)
            n += snprintf(line + n, sizeof line - (size_t)n, " %s %.2f/%.2f", gq_names[k],
                          gq.samples[k] ? gq.sum[k] / gq.samples[k] : 0.0, gq.max[k]);
        if (disjoint && n < (int)sizeof line) n += snprintf(line + n, sizeof line - (size_t)n, " (disjoint)");
    }
    if (n < (int)sizeof line)
        snprintf(line + n, sizeof line - (size_t)n, " | redraws %d (%.1f/frame) %.1f Mpx",
                 gq.redraws, frames ? (double)gq.redraws / frames : 0.0, gq.mpx);
    LOGI("%s (avg/max ms)", line);
    memset(gq.sum, 0, sizeof gq.sum);
    memset(gq.max, 0, sizeof gq.max);
    memset(gq.samples, 0, sizeof gq.samples);
    gq.redraws = 0;
    gq.mpx = 0;
}

static double now_ms(void) {
    struct timespec t;
    clock_gettime(CLOCK_MONOTONIC, &t);
    return t.tv_sec * 1000.0 + t.tv_nsec / 1e6;
}

static void prof_add(int step, double ms) {
    prof.sum[step] += ms;
    if (ms > prof.max[step]) prof.max[step] = ms;
}

static void prof_frame_done(double now) {
    prof.frames++;
    if (prof.since == 0) prof.since = now;
    if (now - prof.since < 1000) return;
    char line[256];
    int n = snprintf(line, sizeof line, "prof %d frames:", prof.frames);
    for (int i = 0; i < P_COUNT && n < (int)sizeof line; i++)
        n += snprintf(line + n, sizeof line - (size_t)n, " %s %.1f/%.1f", prof_names[i],
                      prof.sum[i] / prof.frames, prof.max[i]);
    LOGI("%s (avg/max ms)", line);
    gq_log(prof.frames);
    memset(&prof, 0, sizeof prof);
    prof.since = now;
}

static uint32_t acquire(Chain *c) {
    double t0 = now_ms();
    uint32_t index = 0;
    XrSwapchainImageAcquireInfo ai = {XR_TYPE_SWAPCHAIN_IMAGE_ACQUIRE_INFO};
    xrAcquireSwapchainImage(c->handle, &ai, &index);
    XrSwapchainImageWaitInfo wi = {XR_TYPE_SWAPCHAIN_IMAGE_WAIT_INFO};
    wi.timeout = XR_INFINITE_DURATION;
    xrWaitSwapchainImage(c->handle, &wi);
    prof_add(P_ACQUIRE, now_ms() - t0);
    glBindFramebuffer(GL_FRAMEBUFFER, c->fbos[index]);
    glViewport(0, 0, (GLsizei)c->width, (GLsizei)c->height);
    return index;
}

static void release(Chain *c) {
    glBindFramebuffer(GL_FRAMEBUFFER, 0);
    XrSwapchainImageReleaseInfo ri = {XR_TYPE_SWAPCHAIN_IMAGE_RELEASE_INFO};
    xrReleaseSwapchainImage(c->handle, &ri);
}

static void frame(Home *h, const float *stMatrices) {
    XrFrameWaitInfo fwi = {XR_TYPE_FRAME_WAIT_INFO};
    XrFrameState fs = {XR_TYPE_FRAME_STATE};
    double tWait = now_ms();
    if (XR_FAILED(xrWaitFrame(h->session, &fwi, &fs))) return;
    double tBegin = now_ms();
    prof_add(P_WAIT, tBegin - tWait);
    XrFrameBeginInfo fbi = {XR_TYPE_FRAME_BEGIN_INFO};
    if (XR_FAILED(xrBeginFrame(h->session, &fbi))) return;

    if (h->wantRecenter) { h->wantRecenter = false; recenter(h, fs.predictedDisplayTime); }
    h->frameTime = fs.predictedDisplayTime;
    if (h->recenterDoneRequested) { h->recenterDoneRequested = false; h->recenterDoneAt = fs.predictedDisplayTime; }

    // Input
    double tInput = now_ms();
    const XrActiveActionSet active = {h->actions, XR_NULL_PATH};
    XrActionsSyncInfo sync = {XR_TYPE_ACTIONS_SYNC_INFO};
    sync.countActiveActionSets = 1;
    sync.activeActionSets = &active;
    xrSyncActions(h->session, &sync);
    XrPosef aim[HANDS];
    bool aimValid[HANDS] = {false, false};
    XrPosef grip[HANDS];
    bool gripValid[HANDS] = {false, false};
    XrSpaceLocationFlags aimFlags[HANDS] = {0, 0}, gripFlags[HANDS] = {0, 0};
    bool selActive[HANDS] = {false, false};
    char source[HANDS] = {'-', '-'};  // what the hand's ray came from, for log_input
    for (int hand = 0; hand < HANDS; hand++) {
        XrActionStateGetInfo gi = {XR_TYPE_ACTION_STATE_GET_INFO};
        gi.action = h->selectAction;
        gi.subactionPath = h->handPath[hand];
        XrActionStateBoolean b = {XR_TYPE_ACTION_STATE_BOOLEAN};
        if (XR_SUCCEEDED(xrGetActionStateBoolean(h->session, &gi, &b)) && b.isActive &&
            b.changedSinceLastSync && b.currentState)
            h->activeHand = hand;  // the hand that last pulled its trigger points
        h->selectDown[hand] = b.isActive && b.currentState;
        selActive[hand] = b.isActive;
        if (hand == h->activeHand) h->pressed = b.isActive && b.currentState;

        XrSpaceLocation loc = {XR_TYPE_SPACE_LOCATION};
        XrResult ar = xrLocateSpace(h->aim[hand], h->space, fs.predictedDisplayTime, &loc);
        if (XR_SUCCEEDED(ar)) aimFlags[hand] = loc.locationFlags;
        if (XR_SUCCEEDED(ar) &&
            (loc.locationFlags & XR_SPACE_LOCATION_POSITION_VALID_BIT) &&
            (loc.locationFlags & XR_SPACE_LOCATION_ORIENTATION_VALID_BIT)) {
            aim[hand] = loc.pose;
            aimValid[hand] = true;
            source[hand] = 'C';
        }
        XrSpaceLocation gl = {XR_TYPE_SPACE_LOCATION};
        XrResult gr = xrLocateSpace(h->grip[hand], h->space, fs.predictedDisplayTime, &gl);
        if (XR_SUCCEEDED(gr)) gripFlags[hand] = gl.locationFlags;
        if (XR_SUCCEEDED(gr)) grip[hand] = gl.pose;  // gripValid still needs both bits
        if (XR_SUCCEEDED(gr) &&
            (gl.locationFlags & XR_SPACE_LOCATION_POSITION_VALID_BIT) &&
            (gl.locationFlags & XR_SPACE_LOCATION_ORIENTATION_VALID_BIT)) {
            grip[hand] = gl.pose;
            gripValid[hand] = true;
        }
        if (hand == 0) {
            h->stageInSpaceValid = false;
            XrSpaceLocation st = {XR_TYPE_SPACE_LOCATION};
            if (h->stageSpace != XR_NULL_HANDLE &&
                XR_SUCCEEDED(xrLocateSpace(h->stageSpace, h->space, fs.predictedDisplayTime, &st)) &&
                (st.locationFlags & XR_SPACE_LOCATION_POSITION_VALID_BIT) &&
                (st.locationFlags & XR_SPACE_LOCATION_ORIENTATION_VALID_BIT)) {
                h->stageInSpace = st.pose;
                h->stageInSpaceValid = true;
            }
        }
        // The grip in STAGE, from the two poses already located above: one
        // xrLocateSpace is one call into Monado's service, so a second locate of
        // the same grip costs a round trip for nothing.
        h->stageGrip[hand][3] = 0;
        if (h->stageInSpaceValid && (gripFlags[hand] & XR_SPACE_LOCATION_POSITION_VALID_BIT)) {
            XrPosef st = h->stageInSpace;
            XrVector3f d = {grip[hand].position.x - st.position.x, grip[hand].position.y - st.position.y,
                            grip[hand].position.z - st.position.z};
            XrVector3f g = qrot((XrQuaternionf){-st.orientation.x, -st.orientation.y, -st.orientation.z,
                                                st.orientation.w}, d);
            h->stageGrip[hand][0] = g.x;
            h->stageGrip[hand][1] = g.y;
            h->stageGrip[hand][2] = g.z;
            h->stageGrip[hand][3] = 1;
        }
    }
    {
        XrActionStateGetInfo gi = {XR_TYPE_ACTION_STATE_GET_INFO};
        gi.action = h->backAction;
        XrActionStateBoolean b = {XR_TYPE_ACTION_STATE_BOOLEAN};
        h->back = XR_SUCCEEDED(xrGetActionStateBoolean(h->session, &gi, &b)) && b.isActive &&
                  b.changedSinceLastSync && b.currentState;
    }
    {
        // The pointing hand's grip button (Java starts a move with it, see HomeRenderer).
        XrActionStateGetInfo gi = {XR_TYPE_ACTION_STATE_GET_INFO};
        gi.action = h->squeezeAction;
        gi.subactionPath = h->handPath[h->activeHand];
        XrActionStateBoolean b = {XR_TYPE_ACTION_STATE_BOOLEAN};
        h->squeezed = XR_SUCCEEDED(xrGetActionStateBoolean(h->session, &gi, &b)) && b.isActive && b.currentState;
        XrActionStateGetInfo si = {XR_TYPE_ACTION_STATE_GET_INFO};
        si.action = h->stickAction;
        si.subactionPath = h->handPath[h->activeHand];
        XrActionStateVector2f sv = {XR_TYPE_ACTION_STATE_VECTOR2F};
        if (XR_SUCCEEDED(xrGetActionStateVector2f(h->session, &si, &sv)) && sv.isActive) {
            h->stickX = sv.currentState.x;
            h->stickY = sv.currentState.y;
        } else {
            h->stickX = h->stickY = 0;
        }
    }
    // Hands: a hand with no controller pose points with its aim ray; a
    // pinch is the press, and a new pinch makes that hand the pointer, as a
    // trigger pull does. The menu gesture is Back.
    for (int hand = 0; hand < HANDS; hand++) {
        if (aimValid[hand]) continue;
        bool pinch = false, menu = false;
        if (!hand_aim(h, hand, fs.predictedDisplayTime, &aim[hand], &pinch, &menu)) {
            h->pinched[hand] = false;
            continue;
        }
        aimValid[hand] = true;
        source[hand] = 'H';
        if (pinch && !h->pinched[hand]) h->activeHand = hand;
        h->pinched[hand] = pinch;
        if (hand == h->activeHand) h->pressed = pinch;
        if (menu) h->back = true;
    }
    // Head gaze: with no controller or hand ray at all, the head points and
    // a steady look at one spot clicks (GAZE_DWELL_NS), so panels stay usable
    // before controller input works. Any real ray switches this off.
    bool gazing = false;
    if (!aimValid[HAND_LEFT] && !aimValid[HAND_RIGHT]) {
        XrViewLocateInfo gli = {XR_TYPE_VIEW_LOCATE_INFO};
        gli.viewConfigurationType = XR_VIEW_CONFIGURATION_TYPE_PRIMARY_STEREO;
        gli.displayTime = fs.predictedDisplayTime;
        gli.space = h->space;
        XrViewState gvs = {XR_TYPE_VIEW_STATE};
        XrView gv[2] = {{XR_TYPE_VIEW}, {XR_TYPE_VIEW}};
        uint32_t gn = 0;
        const XrViewStateFlags need = XR_VIEW_STATE_POSITION_VALID_BIT | XR_VIEW_STATE_ORIENTATION_VALID_BIT;
        if (XR_SUCCEEDED(xrLocateViews(h->session, &gli, &gvs, 2, &gn, gv)) && gn >= 1 &&
            (gvs.viewStateFlags & need) == need) {
            aim[h->activeHand] = gv[0].pose;
            if (gn >= 2) {  // between the eyes
                aim[h->activeHand].position.x = (gv[0].pose.position.x + gv[1].pose.position.x) * 0.5f;
                aim[h->activeHand].position.y = (gv[0].pose.position.y + gv[1].pose.position.y) * 0.5f;
                aim[h->activeHand].position.z = (gv[0].pose.position.z + gv[1].pose.position.z) * 0.5f;
            }
            aimValid[h->activeHand] = true;
            source[h->activeHand] = 'G';
            gazing = true;
        }
    }
    log_input(h, aimFlags, gripFlags, selActive, source);
    XrVector3f hitPoint = {0, 0, 0};
    h->hitPanel = aimValid[h->activeHand]
                      ? ray_panels(h, aim[h->activeHand], &h->u, &h->v, &hitPoint)
                      : -1;
    if (h->drag.active) {
        // Captured by the bar: keep the grab on it, follow the ray in this very frame.
        if (!h->panels[h->drag.bar].used || !h->panels[h->drag.win].used) {
            h->drag.active = false;
        } else if (aimValid[h->activeHand]) {
            XrVector3f hp;
            if (ray_plane(&h->panels[h->drag.bar], aim[h->activeHand], &hp)) {
                drag_update(h, hp);
                hitPoint = hp;
            }
            h->hitPanel = h->drag.bar;
        }
    }
    if (h->hitPanel < 0) h->pressed = false;
    else h->hitPoint = (XrVector3f){hitPoint.x, hitPoint.y + (h->stage ? 0.0f : 1.6f), hitPoint.z};
    if (gazing) {
        const XrTime GAZE_DWELL_NS = 1500000000;  // 1.5 s; the click lasts 0.2 s
        const float STEADY = 0.04f;               // panel fractions the gaze may drift
        bool moved = h->hitPanel != h->gazePanel || fabsf(h->u - h->gazeU) > STEADY ||
                     fabsf(h->v - h->gazeV) > STEADY;
        if (moved) {
            h->gazePanel = h->hitPanel;
            h->gazeU = h->u;
            h->gazeV = h->v;
            h->gazeSince = fs.predictedDisplayTime;
            h->gazeFired = false;
        }
        XrTime held = fs.predictedDisplayTime - h->gazeSince;
        h->pressed = h->hitPanel >= 0 && !h->gazeFired && held >= GAZE_DWELL_NS;
        if (h->pressed && held >= GAZE_DWELL_NS + 200000000) { h->pressed = false; h->gazeFired = true; }
    } else {
        h->gazePanel = -1;
    }

    const XrCompositionLayerBaseHeader *layers[2 + MAX_PANELS];
    uint32_t layerCount = 0;
    XrCompositionLayerProjection proj = {XR_TYPE_COMPOSITION_LAYER_PROJECTION};
    XrCompositionLayerProjectionView pv[2];
    XrCompositionLayerProjection oproj = {XR_TYPE_COMPOSITION_LAYER_PROJECTION};
    XrCompositionLayerProjectionView opv[2];
    XrCompositionLayerQuad quads[MAX_PANELS];

    double tRender = now_ms();
    prof_add(P_INPUT, tRender - tInput);
    double tRoom = tRender, tPanels = tRender, tOverlay = tRender;
    if (fs.shouldRender) {
        XrViewLocateInfo vli = {XR_TYPE_VIEW_LOCATE_INFO};
        vli.viewConfigurationType = XR_VIEW_CONFIGURATION_TYPE_PRIMARY_STEREO;
        vli.displayTime = fs.predictedDisplayTime;
        vli.space = h->space;
        XrViewState vs = {XR_TYPE_VIEW_STATE};
        XrView views[2] = {{XR_TYPE_VIEW}, {XR_TYPE_VIEW}};
        uint32_t nv = 0;
        xrLocateViews(h->session, &vli, &vs, 2, &nv, views);
        tRoom = now_ms();
        prof_add(P_LOCATE, tRoom - tRender);
        gq_begin(G_ROOM);

        Vertex lines[800];   // grid 84, boundary up to 256, lasers 4, controllers 108, recenter ring 96
        int roomCount = 0;
        int lineCount = build_lines(h, lines, 800, &roomCount, aim, aimValid, hitPoint, grip, gripValid);
        bool useOverlay = h->overlay[0].handle != XR_NULL_HANDLE;
        glBindBuffer(GL_ARRAY_BUFFER, h->vbo);
        glBufferData(GL_ARRAY_BUFFER, lineCount * (GLsizeiptr)sizeof(Vertex), lines, GL_STREAM_DRAW);
        glEnableVertexAttribArray(0);
        glVertexAttribPointer(0, 3, GL_FLOAT, GL_FALSE, sizeof(Vertex), (void *)0);
        glEnableVertexAttribArray(1);
        glVertexAttribPointer(1, 4, GL_FLOAT, GL_FALSE, sizeof(Vertex), (void *)(3 * sizeof(float)));
        glEnable(GL_BLEND);
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);

        if (nv > 0) {
            acquire(&h->eye[0]);
            // A dark room; an overlay has none (it is cleared clear and not submitted).
            if (h->overlaySession) glClearColor(0, 0, 0, 0);
            else glClearColor(0.02f, 0.03f, 0.06f, 1);
            glClear(GL_COLOR_BUFFER_BIT);
        }
        for (uint32_t i = 0; i < nv && i < h->viewCount; i++) {
            glViewport((GLint)(i * h->eyeW), 0, (GLsizei)h->eyeW, (GLsizei)h->eyeH);
            float p[16], v[16], mvp[16];
            mat_projection(p, views[i].fov, 0.05f, 100);
            mat_view(v, views[i].pose);
            mat_mul(mvp, p, v);
            if (h->env && !h->overlaySession) {
                XrPosef rotOnly = views[i].pose;
                rotOnly.position = (XrVector3f){0, 0, 0};
                float vr[16], skyMvp[16];
                mat_view(vr, rotOnly);
                mat_mul(skyMvp, p, vr);
                env_draw(h->env, skyMvp, mvp, h->stage ? 0.0f : -1.6f);
                glEnable(GL_BLEND);
                glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
                glBindBuffer(GL_ARRAY_BUFFER, h->vbo);
                glEnableVertexAttribArray(0);
                glVertexAttribPointer(0, 3, GL_FLOAT, GL_FALSE, sizeof(Vertex), (void *)0);
                glEnableVertexAttribArray(1);
                glVertexAttribPointer(1, 4, GL_FLOAT, GL_FALSE, sizeof(Vertex), (void *)(3 * sizeof(float)));
            }
            glUseProgram(h->lineProgram);
            glUniformMatrix4fv(h->lineMvpLoc, 1, GL_FALSE, mvp);
            if (!h->overlaySession) glDrawArrays(GL_LINES, 0, useOverlay ? roomCount : lineCount);
            pv[i] = (XrCompositionLayerProjectionView){XR_TYPE_COMPOSITION_LAYER_PROJECTION_VIEW};
            pv[i].pose = views[i].pose;
            pv[i].fov = views[i].fov;
            pv[i].subImage.swapchain = h->eye[0].handle;
            pv[i].subImage.imageRect.offset.x = (int32_t)(i * h->eyeW);
            pv[i].subImage.imageRect.extent.width = (int32_t)h->eyeW;
            pv[i].subImage.imageRect.extent.height = (int32_t)h->eyeH;
        }
        if (nv > 0) release(&h->eye[0]);
        glDisable(GL_BLEND);
        proj.space = h->space;
        proj.viewCount = nv < h->viewCount ? nv : h->viewCount;
        proj.views = pv;
        if (!h->overlaySession) layers[layerCount++] = (const XrCompositionLayerBaseHeader *)&proj;

        gq_end(G_ROOM);
        tPanels = now_ms();
        prof_add(P_ROOM, tPanels - tRoom);
        gq_begin(G_PANELS);
        // The panels: copy each surface into its quad layer's image and
        // draw the cursor on the one the pointer is on.
        glUseProgram(h->panelProgram);
        glActiveTexture(GL_TEXTURE0);
        glUniform1i(h->panelTexLoc, 0);
        // Two passes: a quad layer is drawn in submission order, so passive panels (a dragged icon)
        // go last and always end up on top.
        for (int k = 0; k < 2 * MAX_PANELS; k++) {
            int i = k % MAX_PANELS;
            Panel *p = &h->panels[i];
            if (!p->used || p->hidden || !p->chain.handle) continue;
            if ((k >= MAX_PANELS) != p->passive) continue;
            // Redraw only when the surface has a new frame or the cursor moved; otherwise
            // the swapchain's last released image is submitted again.
            float on = h->hitPanel == i ? 1.0f : 0.0f;
            // A held controller jitters by fractions of a pixel every frame; a redraw for
            // that is one acquire, wait and release in Monado's service plus a copy.
            bool cursorMoved = on > 0 && (fabsf(h->u - p->curU) * (float)p->chain.width >= 0.5f ||
                                          fabsf(h->v - p->curV) * (float)p->chain.height >= 0.5f);
            bool redraw = !p->drawn || (h->dirtyMask >> i & 1) || on != p->curOn || cursorMoved;
            if (redraw) {
            p->drawn = true;
            p->curOn = on; p->curU = h->u; p->curV = h->v;
            gq.redraws++;
            gq.mpx += (double)p->chain.width * p->chain.height / 1e6;
            acquire(&p->chain);
            glBindTexture(GL_TEXTURE_EXTERNAL_OES, p->texture);
            glUniformMatrix4fv(h->panelStLoc, 1, GL_FALSE,
                               stMatrices + 16 * i);
            glUniform2f(h->panelSizeLoc, (float)p->chain.width,
                        (float)p->chain.height);
            {
                // Per-edge corners as stock sends them (spec 17 capture: window top 20, its bar
                // bottom 20, others all 20), at most half the height.
                float lim = 0.5f * (float)p->chain.height;
                glUniform2f(h->panelRadiiLoc,
                            p->rTop < lim ? p->rTop : lim, p->rBottom < lim ? p->rBottom : lim);
            }
            glUniform1f(h->panelZoneLoc, p->handleZone);
            glUniform3f(h->panelCursorLoc, h->u, h->v,
                        h->hitPanel == i ? 1.0f : 0.0f);
            glDrawArrays(GL_TRIANGLES, 0, 3);
            release(&p->chain);
            }
            XrCompositionLayerQuad *q = &quads[i];
            *q = (XrCompositionLayerQuad){XR_TYPE_COMPOSITION_LAYER_QUAD};
            q->space = h->space;
            q->eyeVisibility = XR_EYE_VISIBILITY_BOTH;
            q->subImage.swapchain = p->chain.handle;
            q->layerFlags = XR_COMPOSITION_LAYER_BLEND_TEXTURE_SOURCE_ALPHA_BIT;  // rounded corners
            q->subImage.imageRect.extent.width = (int32_t)p->chain.width;
            q->subImage.imageRect.extent.height = (int32_t)p->chain.height;
            q->pose = p->pose;
            q->size = (XrExtent2Df){p->widthM, p->heightM};
            layers[layerCount++] = (const XrCompositionLayerBaseHeader *)q;
        }

        gq_end(G_PANELS);
        tOverlay = now_ms();
        prof_add(P_PANELS, tOverlay - tPanels);
        gq_begin(G_OVERLAY);
        // Lasers and controllers go in a second projection layer after the
        // panels, so a panel never hides them. Transparent where nothing is drawn.
        if (useOverlay && lineCount > roomCount) {
            glEnable(GL_BLEND);
            glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
            glBindBuffer(GL_ARRAY_BUFFER, h->vbo);
            glEnableVertexAttribArray(0);
            glVertexAttribPointer(0, 3, GL_FLOAT, GL_FALSE, sizeof(Vertex), (void *)0);
            glEnableVertexAttribArray(1);
            glVertexAttribPointer(1, 4, GL_FLOAT, GL_FALSE, sizeof(Vertex), (void *)(3 * sizeof(float)));
            glUseProgram(h->lineProgram);
            if (nv > 0) {
                acquire(&h->overlay[0]);
                glClearColor(0, 0, 0, 0);
                glClear(GL_COLOR_BUFFER_BIT);
            }
            for (uint32_t i = 0; i < nv && i < h->viewCount; i++) {
                glViewport((GLint)(i * h->overW), 0, (GLsizei)h->overW, (GLsizei)h->overH);
                float p[16], v[16], mvp[16];
                mat_projection(p, views[i].fov, 0.05f, 100);
                mat_view(v, views[i].pose);
                mat_mul(mvp, p, v);
                glUniformMatrix4fv(h->lineMvpLoc, 1, GL_FALSE, mvp);
                glDrawArrays(GL_LINES, roomCount, lineCount - roomCount);
                opv[i] = pv[i];
                opv[i].subImage.swapchain = h->overlay[0].handle;
                opv[i].subImage.imageRect.offset.x = (int32_t)(i * h->overW);
                opv[i].subImage.imageRect.extent.width = (int32_t)h->overW;
                opv[i].subImage.imageRect.extent.height = (int32_t)h->overH;
            }
            if (nv > 0) release(&h->overlay[0]);
            glDisable(GL_BLEND);
            oproj.layerFlags = XR_COMPOSITION_LAYER_BLEND_TEXTURE_SOURCE_ALPHA_BIT;
            oproj.space = h->space;
            oproj.viewCount = proj.viewCount;
            oproj.views = opv;
            layers[layerCount++] = (const XrCompositionLayerBaseHeader *)&oproj;
        }
    }

    if (fs.shouldRender) gq_end(G_OVERLAY);
    double tEnd = now_ms();
    if (fs.shouldRender) prof_add(P_OVERLAY, tEnd - tOverlay);
    XrFrameEndInfo fei = {XR_TYPE_FRAME_END_INFO};
    fei.displayTime = fs.predictedDisplayTime;
    fei.environmentBlendMode = XR_ENVIRONMENT_BLEND_MODE_OPAQUE;
    fei.layerCount = layerCount;
    fei.layers = layers;
    xrEndFrame(h->session, &fei);
    double tDone = now_ms();
    prof_add(P_END, tDone - tEnd);
    prof_add(P_WORK, tDone - tBegin);  // everything between xrBeginFrame and the end of xrEndFrame
    gq_frame_done();
    prof_frame_done(tDone);
}

// ---- JNI ------------------------------------------------------------------

#define JNI(name) Java_io_github_bubbagum88_betta_home_HomeRenderer_##name

JNIEXPORT jlong JNICALL JNI(nativeCreate)(JNIEnv *env, jclass cls, jobject activity,
                                          jboolean overlay) {
    (void)cls;
    return (jlong)(intptr_t)home_create(env, activity, overlay == JNI_TRUE);
}

// Adds a panel (render thread, between frames). Position in metres, in
// front of a standing user (y = eye height 1.6 m is level with the eyes),
// turned by yaw radians. Returns its index, or -1.
JNIEXPORT jint JNICALL JNI(nativeAddPanel)(JNIEnv *env, jclass cls, jlong handle, jint widthPx,
                                           jint heightPx, jfloat widthM, jfloat x, jfloat y,
                                           jfloat z, jfloat yaw) {
    (void)env; (void)cls;
    return panel_add((Home *)(intptr_t)handle, (uint32_t)widthPx, (uint32_t)heightPx, widthM,
                     (XrVector3f){x, y, z}, yaw);
}

// Moves and scales a panel (render thread, between frames); the pixel size
// stays. Same position convention as nativeAddPanel.
// Starts moving (resize false) or resizing a window, from where the pointer is now:
// by its control bar, or for a resize by one of the window's corners (side -1 left,
// 1 right). The grab is held on the bar's plane, which is the window's plane. scaleLo / scaleHi bound a resize; widthDeg0 is the window's
// width in degrees of view.
JNIEXPORT void JNICALL JNI(nativeBeginDrag)(JNIEnv *env, jclass cls, jlong handle, jint win, jint bar,
                                            jboolean resize, jint side, jfloat scaleLo,
                                            jfloat scaleHi, jfloat widthDeg0) {
    (void)env; (void)cls;
    Home *h = (Home *)(intptr_t)handle;
    if (win < 0 || win >= MAX_PANELS || bar < 0 || bar >= MAX_PANELS) return;
    if (!h->panels[win].used || !h->panels[bar].used) return;
    Panel *w = &h->panels[win];
    float off = h->stage ? 0.0f : 1.6f;
    h->drag.active = true;
    h->drag.resize = resize;
    h->drag.side = side < 0 ? -1.0f : 1.0f;
    h->drag.win = win;
    h->drag.bar = bar;
    h->drag.hitYaw0 = atan2f(-h->hitPoint.x, -h->hitPoint.z);
    h->drag.hitY0 = h->hitPoint.y;   // already standing-user metres
    h->drag.yaw0 = atan2f(-w->pose.position.x, -w->pose.position.z);
    h->drag.y0 = w->pose.position.y + off;
    h->drag.dist = hypotf(w->pose.position.x, w->pose.position.z);
    h->drag.widthM0 = w->widthM;
    h->drag.widthDeg0 = widthDeg0;
    h->drag.lo = scaleLo;
    h->drag.hi = scaleHi;
    h->drag.yaw = h->drag.yaw0;
    h->drag.y = h->drag.y0;
    h->drag.widthM = w->widthM;
    h->drag.scale = 1.0f;
}

// Ends the drag. out = {yaw, height (standing-user metres), width in metres, scale}.
JNIEXPORT void JNICALL JNI(nativeEndDrag)(JNIEnv *env, jclass cls, jlong handle, jfloatArray out) {
    (void)cls;
    Home *h = (Home *)(intptr_t)handle;
    float o[4] = {h->drag.yaw, h->drag.y, h->drag.widthM, h->drag.scale};
    (*env)->SetFloatArrayRegion(env, out, 0, 4, o);
    h->drag.active = false;
}

JNIEXPORT void JNICALL JNI(nativeSetPanelPose)(JNIEnv *env, jclass cls, jlong handle, jint index,
                                               jfloat widthM, jfloat x, jfloat y, jfloat z,
                                               jfloat yaw) {
    (void)env; (void)cls;
    Home *h = (Home *)(intptr_t)handle;
    if (index < 0 || index >= MAX_PANELS || !h->panels[index].used) return;
    Panel *p = &h->panels[index];
    p->widthM = widthM;
    p->heightM = widthM * (float)p->chain.height / (float)p->chain.width;
    if (!h->stage) y -= 1.6f;
    p->pose.position = (XrVector3f){x, y, z};
    p->pose.orientation = panel_orientation(yaw, p->pitch);
}

// Tilts a panel about its own x axis (render thread), radians; negative turns its face up
// toward a user above it. Kept through later moves (nativeSetPanelPose, drags).
JNIEXPORT void JNICALL JNI(nativeSetPanelPitch)(JNIEnv *env, jclass cls, jlong handle, jint index,
                                                jfloat pitch, jfloat yaw) {
    (void)env; (void)cls;
    Home *h = (Home *)(intptr_t)handle;
    if (index < 0 || index >= MAX_PANELS || !h->panels[index].used) return;
    h->panels[index].pitch = pitch;
    h->panels[index].pose.orientation = panel_orientation(yaw, pitch);
}

// Monado's hold-to-recenter progress (0..1) and, when done is true, a recenter just
// completed: the ring plays its closing animation (any thread; read by the render thread).
JNIEXPORT void JNICALL JNI(nativeSetRecenterRing)(JNIEnv *env, jclass cls, jlong handle, jfloat hold,
                                                  jboolean done) {
    (void)env; (void)cls;
    Home *h = (Home *)(intptr_t)handle;
    h->recenterHold = hold < 0 ? 0 : (hold > 1 ? 1 : hold);
    if (done) h->recenterDoneRequested = true;
}

// Space in metres a bar-like panel keeps below the panel it follows during a drag (render thread).
JNIEXPORT void JNICALL JNI(nativeSetBarGap)(JNIEnv *env, jclass cls, jlong handle, jint index, jfloat gap) {
    (void)env; (void)cls;
    Home *h = (Home *)(intptr_t)handle;
    if (index < 0 || index >= MAX_PANELS || !h->panels[index].used) return;
    h->panels[index].barGap = gap;
}

// Corner radii in image pixels for the top and bottom edges (render thread); 0 is square.
JNIEXPORT void JNICALL JNI(nativeSetPanelCorners)(JNIEnv *env, jclass cls, jlong handle, jint index,
                                                  jfloat top, jfloat bottom) {
    (void)env; (void)cls;
    Home *h = (Home *)(intptr_t)handle;
    if (index < 0 || index >= MAX_PANELS || !h->panels[index].used) return;
    h->panels[index].rTop = top;
    h->panels[index].rBottom = bottom;
    h->panels[index].drawn = false;
}

// Marks a window resizable from its corners (render thread): zone is the corner zone in
// image pixels (spec 47: 24 dp), 0 for none. Only drawing uses it; HomeRenderer starts the resize.
JNIEXPORT void JNICALL JNI(nativeSetPanelHandles)(JNIEnv *env, jclass cls, jlong handle, jint index,
                                                  jfloat zone) {
    (void)env; (void)cls;
    Home *h = (Home *)(intptr_t)handle;
    if (index < 0 || index >= MAX_PANELS || !h->panels[index].used) return;
    h->panels[index].handleZone = zone;
    h->panels[index].drawn = false;
}

// Hides or shows a panel (render thread): a hidden panel is not drawn, submitted or hit.
JNIEXPORT void JNICALL JNI(nativeSetPanelHidden)(JNIEnv *env, jclass cls, jlong handle, jint index,
                                                 jboolean hidden) {
    (void)env; (void)cls;
    Home *h = (Home *)(intptr_t)handle;
    if (index < 0 || index >= MAX_PANELS || !h->panels[index].used) return;
    h->panels[index].hidden = hidden == JNI_TRUE;
    if (h->panels[index].hidden && h->hitPanel == index) h->hitPanel = -1;
    h->panels[index].drawn = false;   // redraw once when it comes back
}

// Makes a panel passive (render thread): still drawn and submitted, but the pointer ray passes
// through it, so a dragged icon held under the pointer never hides the panel behind it.
JNIEXPORT void JNICALL JNI(nativeSetPanelPassive)(JNIEnv *env, jclass cls, jlong handle, jint index,
                                                  jboolean passive) {
    (void)env; (void)cls;
    Home *h = (Home *)(intptr_t)handle;
    if (index < 0 || index >= MAX_PANELS || !h->panels[index].used) return;
    h->panels[index].passive = passive == JNI_TRUE;
    if (h->panels[index].passive && h->hitPanel == index) h->hitPanel = -1;
}

// Gives a panel a new pixel size (render thread, between frames): its
// swapchain is made again and the texture stays. The caller resizes the
// surface's buffer and the display behind it.
JNIEXPORT jboolean JNICALL JNI(nativeResizePanel)(JNIEnv *env, jclass cls, jlong handle, jint index,
                                                  jint widthPx, jint heightPx, jfloat widthM) {
    (void)env; (void)cls;
    Home *h = (Home *)(intptr_t)handle;
    if (index < 0 || index >= MAX_PANELS || !h->panels[index].used) return JNI_FALSE;
    Panel *p = &h->panels[index];
    chain_destroy(&p->chain);
    if (!chain_create(h, &p->chain, (uint32_t)widthPx, (uint32_t)heightPx, h->format)) {
        LOGE("panel %d: resize to %dx%d failed", index, widthPx, heightPx);
        return JNI_FALSE;
    }
    p->drawn = false;
    p->widthM = widthM;
    p->heightM = widthM * (float)heightPx / (float)widthPx;
    LOGI("panel %d: resized to %dx%d px, %.2f m wide", index, widthPx, heightPx, widthM);
    return JNI_TRUE;
}

JNIEXPORT jint JNICALL JNI(nativePanelTexture)(JNIEnv *env, jclass cls, jlong handle, jint index) {
    (void)env; (void)cls;
    Home *h = (Home *)(intptr_t)handle;
    if (index < 0 || index >= MAX_PANELS || !h->panels[index].used) return 0;
    return (jint)h->panels[index].texture;
}

JNIEXPORT void JNICALL JNI(nativeRemovePanel)(JNIEnv *env, jclass cls, jlong handle, jint index) {
    (void)env; (void)cls;
    panel_remove((Home *)(intptr_t)handle, index);
}

// Draws the home in the scene file at path, or the dome again for a null path.
// Render thread only (it owns the GL context). True when the scene is drawn.
JNIEXPORT jboolean JNICALL JNI(nativeSetEnvironment)(JNIEnv *env, jclass cls, jlong handle, jstring path) {
    (void)cls;
    Home *h = (Home *)(intptr_t)handle;
    if (!h || !h->env) return JNI_FALSE;
    const char *p = path ? (*env)->GetStringUTFChars(env, path, NULL) : NULL;
    char err[160] = "";
    bool ok = env_set_scene(h->env, p, err, sizeof err);
    if (p) (*env)->ReleaseStringUTFChars(env, path, p);
    if (p && !ok) LOGE("home scene not loaded: %s", err[0] ? err : "no triangles");
    else if (p) LOGI("home scene loaded; watch the prof lines (room = what the home costs)");
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jint JNICALL JNI(nativeMaxPanels)(JNIEnv *env, jclass cls) {
    (void)env; (void)cls;
    return MAX_PANELS;
}

// One step: events, then a frame if the session runs. stMatrices holds 16
// floats per panel slot. out = {panel or -1, u, v, pressed, back, hit x, y, z}; the hit point is
// where the pointer last met a panel, in the same standing-user metres panels are placed in. Returns false
// when the app should close.
JNIEXPORT jboolean JNICALL JNI(nativeFrame)(JNIEnv *env, jclass cls, jlong handle,
                                            jfloatArray stMatrices, jfloatArray out, jint dirty) {
    (void)cls;
    Home *h = (Home *)(intptr_t)handle;
    h->dirtyMask = (uint32_t)dirty;
    poll_events(h);
    if (h->exitRequested && h->running && !h->quit) {
        xrRequestExitSession(h->session);
        h->exitRequested = false;
    }
    if (h->exitRequested && !h->running) h->quit = true;  // nothing to end
    if (h->running) {
        float m[16 * MAX_PANELS];
        (*env)->GetFloatArrayRegion(env, stMatrices, 0, 16 * MAX_PANELS, m);
        frame(h, m);
    } else {
        usleep(10000);  // idle until the runtime says READY; xrWaitFrame paces us otherwise
    }
    // Another client may hold the focus (multi-client runtime, e.g. a VR app
    // in front of Home): Home keeps drawing but must not click or go back.
    bool focused = h->state == XR_SESSION_STATE_FOCUSED;
    // 0-7: pointer; 8-15: each hand's grip in STAGE (x, y, z, valid), hand 0 first.
    float o[19] = {(float)h->hitPanel, h->u, h->v, focused && h->pressed ? 1.0f : 0.0f,
                   focused && h->back ? 1.0f : 0.0f, h->hitPoint.x, h->hitPoint.y, h->hitPoint.z};
    for (int hand = 0; hand < HANDS && hand < 2; hand++)
        for (int k = 0; k < 4; k++) o[8 + 4 * hand + k] = h->stageGrip[hand][k];
    o[16] = focused && h->squeezed ? 1.0f : 0.0f;   // 16: grip button held on the pointing hand
    o[17] = focused ? h->stickX : 0.0f;             // 17, 18: its thumbstick (y up)
    o[18] = focused ? h->stickY : 0.0f;
    h->back = false;
    (*env)->SetFloatArrayRegion(env, out, 0, 19, o);
    return h->quit ? JNI_FALSE : JNI_TRUE;
}

// The play-area boundary, x/z pairs in STAGE; an empty array clears it. Render thread.
JNIEXPORT void JNICALL JNI(nativeSetBoundary)(JNIEnv *env, jclass cls, jlong handle, jfloatArray xz) {
    (void)cls;
    Home *h = (Home *)(intptr_t)handle;
    if (!h) return;
    jsize len = xz ? (*env)->GetArrayLength(env, xz) : 0;
    int n = len / 2;
    if (n > MAX_BOUNDARY) n = MAX_BOUNDARY;
    if (n > 0) (*env)->GetFloatArrayRegion(env, xz, 0, 2 * n, h->boundary);
    h->boundaryN = n >= 3 ? n : 0;
    LOGI("boundary: %d points", h->boundaryN);
}

JNIEXPORT void JNICALL JNI(nativeRequestExit)(JNIEnv *env, jclass cls, jlong handle) {
    (void)env; (void)cls;
    ((Home *)(intptr_t)handle)->exitRequested = true;
}

JNIEXPORT void JNICALL JNI(nativeRecenter)(JNIEnv *env, jclass cls, jlong handle) {
    (void)env; (void)cls;
    Home *h = (Home *)(intptr_t)handle;
    if (h) h->wantRecenter = true;  // read by the render thread at the next frame
}

JNIEXPORT void JNICALL JNI(nativeDestroy)(JNIEnv *env, jclass cls, jlong handle) {
    (void)env; (void)cls;
    Home *h = (Home *)(intptr_t)handle;
    if (!h) return;
    for (int i = 0; i < MAX_PANELS; i++)
        if (h->panels[i].used) glDeleteTextures(1, &h->panels[i].texture);
    env_destroy(h->env);
    xrDestroyInstance(h->instance);  // frees the session, spaces and swapchains
    eglMakeCurrent(h->display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
    eglDestroySurface(h->display, h->pbuffer);
    eglDestroyContext(h->display, h->context);
    free(h->eye[0].images); free(h->eye[0].fbos);
    free(h->eye[1].images); free(h->eye[1].fbos);
    free(h->overlay[0].images); free(h->overlay[0].fbos);
    free(h->overlay[1].images); free(h->overlay[1].fbos);
    for (int i = 0; i < MAX_PANELS; i++) { free(h->panels[i].chain.images); free(h->panels[i].chain.fbos); }
    free(h);
}
