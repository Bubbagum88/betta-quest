// Betta XR probe: what does Meta's OpenXR runtime offer a non-Meta app?
// Written from the OpenXR 1.0 specification only. No Meta code or headers.
#include <jni.h>
#include <stdarg.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#ifndef XR_USE_PLATFORM_ANDROID
#define XR_USE_PLATFORM_ANDROID
#endif
#include <openxr/openxr.h>
#include <openxr/openxr_platform.h>

// The extensions the plan depends on. VrShell asks for all of these
// (strings in libshell.so); which ones a non-Meta app gets is the question.
static const char *const kWatched[] = {
    "XR_FBI_system_application_internal",
    "XR_FB_overlay",
    "XR_KHR_android_surface_swapchain",
    "XR_FB_android_surface_swapchain_create",
    "XR_KHR_composition_layer_cylinder",
    "XR_KHR_composition_layer_equirect2",
    "XR_FB_composition_layer_secure_content",
    "XR_FB_render_model",
    "XR_EXT_hand_tracking",
    "XR_FB_hand_tracking_aim",
    "XR_FB_display_refresh_rate",
    "XR_OCULUS_common_reference_spaces",
};

typedef struct { char *buf; size_t len, cap; } Report;

static void say(Report *r, const char *fmt, ...) {
    va_list ap;
    for (;;) {
        va_start(ap, fmt);
        int n = vsnprintf(r->buf + r->len, r->cap - r->len, fmt, ap);
        va_end(ap);
        if (n < 0) return;
        if ((size_t)n < r->cap - r->len) { r->len += (size_t)n; return; }
        size_t cap = r->cap * 2 + (size_t)n;
        char *b = realloc(r->buf, cap);
        if (!b) return;
        r->buf = b; r->cap = cap;
    }
}

static const char *res(XrResult x) {
    switch (x) {
    case XR_SUCCESS: return "XR_SUCCESS";
    case XR_ERROR_RUNTIME_UNAVAILABLE: return "XR_ERROR_RUNTIME_UNAVAILABLE";
    case XR_ERROR_RUNTIME_FAILURE: return "XR_ERROR_RUNTIME_FAILURE";
    case XR_ERROR_EXTENSION_NOT_PRESENT: return "XR_ERROR_EXTENSION_NOT_PRESENT";
    case XR_ERROR_API_VERSION_UNSUPPORTED: return "XR_ERROR_API_VERSION_UNSUPPORTED";
    case XR_ERROR_FORM_FACTOR_UNAVAILABLE: return "XR_ERROR_FORM_FACTOR_UNAVAILABLE";
    default: return "other";
    }
}

static void probe(Report *r, JNIEnv *env, jobject activity) {
    JavaVM *vm = NULL;
    (*env)->GetJavaVM(env, &vm);

    PFN_xrInitializeLoaderKHR initLoader = NULL;
    xrGetInstanceProcAddr(XR_NULL_HANDLE, "xrInitializeLoaderKHR",
                          (PFN_xrVoidFunction *)&initLoader);
    if (!initLoader) { say(r, "loader: no xrInitializeLoaderKHR\n"); return; }
    XrLoaderInitInfoAndroidKHR li = {XR_TYPE_LOADER_INIT_INFO_ANDROID_KHR};
    li.applicationVM = vm;
    li.applicationContext = activity;
    XrResult x = initLoader((const XrLoaderInitInfoBaseHeaderKHR *)&li);
    say(r, "xrInitializeLoaderKHR %s (%d)\n", res(x), x);
    if (XR_FAILED(x)) return;

    // 1. Every extension offered to this app.
    uint32_t n = 0;
    x = xrEnumerateInstanceExtensionProperties(NULL, 0, &n, NULL);
    say(r, "xrEnumerateInstanceExtensionProperties %s, %u extensions\n", res(x), n);
    if (XR_FAILED(x)) return;
    XrExtensionProperties *ext = calloc(n, sizeof *ext);
    if (!ext) return;
    for (uint32_t i = 0; i < n; i++) ext[i].type = XR_TYPE_EXTENSION_PROPERTIES;
    xrEnumerateInstanceExtensionProperties(NULL, n, &n, ext);
    for (uint32_t i = 0; i < n; i++)
        say(r, "  offered %s v%u\n", ext[i].extensionName, ext[i].extensionVersion);

    // 2. The ones the plan needs, yes or no.
    const char *enable[sizeof kWatched / sizeof *kWatched + 1];
    uint32_t nEnable = 0;
    enable[nEnable++] = XR_KHR_ANDROID_CREATE_INSTANCE_EXTENSION_NAME;
    for (size_t w = 0; w < sizeof kWatched / sizeof *kWatched; w++) {
        int found = 0;
        for (uint32_t i = 0; i < n; i++)
            if (!strcmp(ext[i].extensionName, kWatched[w])) found = 1;
        say(r, "watched %-42s %s\n", kWatched[w], found ? "OFFERED" : "missing");
    }

    // 3. An instance with only the Android extension: proves the runtime
    //    accepts us at all, and names the runtime.
    XrInstanceCreateInfoAndroidKHR ai = {XR_TYPE_INSTANCE_CREATE_INFO_ANDROID_KHR};
    ai.applicationVM = vm;
    ai.applicationActivity = activity;
    XrInstanceCreateInfo ci = {XR_TYPE_INSTANCE_CREATE_INFO};
    ci.next = &ai;
    strcpy(ci.applicationInfo.applicationName, "Betta XR probe");
    ci.applicationInfo.applicationVersion = 1;
    strcpy(ci.applicationInfo.engineName, "Betta");
    ci.applicationInfo.apiVersion = XR_MAKE_VERSION(1, 0, 34);  // v50 is OpenXR 1.0
    ci.enabledExtensionCount = nEnable;
    ci.enabledExtensionNames = enable;
    XrInstance inst = XR_NULL_HANDLE;
    x = xrCreateInstance(&ci, &inst);
    say(r, "xrCreateInstance %s (%d)\n", res(x), x);
    free(ext);
    if (XR_FAILED(x)) return;

    XrInstanceProperties ip = {XR_TYPE_INSTANCE_PROPERTIES};
    if (XR_SUCCEEDED(xrGetInstanceProperties(inst, &ip)))
        say(r, "runtime %s %u.%u.%u\n", ip.runtimeName,
            XR_VERSION_MAJOR(ip.runtimeVersion), XR_VERSION_MINOR(ip.runtimeVersion),
            XR_VERSION_PATCH(ip.runtimeVersion));

    XrSystemGetInfo sg = {XR_TYPE_SYSTEM_GET_INFO};
    sg.formFactor = XR_FORM_FACTOR_HEAD_MOUNTED_DISPLAY;
    XrSystemId sys = XR_NULL_SYSTEM_ID;
    x = xrGetSystem(inst, &sg, &sys);
    say(r, "xrGetSystem %s (%d)\n", res(x), x);
    if (XR_SUCCEEDED(x)) {
        XrSystemProperties sp = {XR_TYPE_SYSTEM_PROPERTIES};
        if (XR_SUCCEEDED(xrGetSystemProperties(inst, sys, &sp)))
            say(r, "system %s vendor 0x%x max layers %u max swapchain %ux%u\n",
                sp.systemName, sp.vendorId, sp.graphicsProperties.maxLayerCount,
                sp.graphicsProperties.maxSwapchainImageWidth,
                sp.graphicsProperties.maxSwapchainImageHeight);
    }
    xrDestroyInstance(inst);
    say(r, "done\n");
}

JNIEXPORT jstring JNICALL
Java_io_github_bubbagum88_betta_xrprobe_ProbeActivity_probe(JNIEnv *env, jclass cls,
                                                            jobject activity) {
    (void)cls;
    Report r = {malloc(4096), 0, 4096};
    if (!r.buf) return (*env)->NewStringUTF(env, "out of memory\n");
    r.buf[0] = 0;
    probe(&r, env, activity);
    jstring s = (*env)->NewStringUTF(env, r.buf);
    free(r.buf);
    return s;
}
