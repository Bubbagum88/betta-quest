/* Betta window manager desktop. See wm_desktop.h. */
#include "wm_desktop.h"

#include <string.h>

bool wm_desktop_init(WmDesktop *d, WmDesktopType type, int monitors) {
    memset(d, 0, sizeof *d);
    if (monitors != 1 && monitors != 3) return false;
    d->type = type;
    d->count = monitors;
    d->defaultMonitor = monitors / 2;
    for (int i = 0; i < monitors; i++) d->m[i].fg = WM_NO_PANEL;
    return true;
}

bool wm_desktop_allows(WmDesktopType type, WmCoopState state) {
    if (type == WM_DESKTOP_INVALID) return false;
    if (state == WM_COOP_IMMERSIVE) return type == WM_DESKTOP_EXCLUSIVE || type == WM_DESKTOP_TABLET;
    return true;
}

static bool valid(const WmDesktop *d, int m) { return m >= 0 && m < d->count; }

int wm_desktop_find(const WmDesktop *d, int panel) {
    if (panel == WM_NO_PANEL) return -1;
    for (int i = 0; i < d->count; i++) {
        if (d->m[i].fg == panel) return i;
        for (int k = 0; k < d->m[i].bgCount; k++)
            if (d->m[i].bg[k] == panel) return i;
    }
    return -1;
}

int wm_desktop_target(const WmDesktop *d, int panel, int explicitMonitor, WmTarget target,
                      int source) {
    int have = wm_desktop_find(d, panel);
    if (have >= 0) return have;
    if (d->type != WM_DESKTOP_COOPERATIVE) return d->defaultMonitor;
    if (valid(d, explicitMonitor)) return explicitMonitor;
    if (target == WM_TARGET_SELF) return wm_desktop_find(d, source);
    if (target == WM_TARGET_OTHER) {
        int s = wm_desktop_find(d, source);
        if (s < 0 || d->count < 2) return -1;
        /* Walk the monitors in order keeping the latest non-source one;
         * stop right after passing the source. */
        int pick = -1;
        bool prevWasSource = false;
        for (int i = 0; i < d->count; i++) {
            if (i != s) {
                pick = i;
                if (prevWasSource) break;
            }
            prevWasSource = i == s;
        }
        return pick;
    }
    return d->defaultMonitor;
}

static void bg_remove(WmMonitor *m, int panel) {
    for (int k = 0; k < m->bgCount; k++) {
        if (m->bg[k] != panel) continue;
        memmove(&m->bg[k], &m->bg[k + 1], (size_t)(m->bgCount - k - 1) * sizeof m->bg[0]);
        m->bgCount--;
        return;
    }
}

static int bg_push(WmMonitor *m, int panel) {
    int dropped = WM_NO_PANEL;
    if (m->bgCount == WM_MAX_BG) dropped = m->bg[--m->bgCount];
    memmove(&m->bg[1], &m->bg[0], (size_t)m->bgCount * sizeof m->bg[0]);
    m->bg[0] = panel;
    m->bgCount++;
    return dropped;
}

bool wm_desktop_remove(WmDesktop *d, int panel) {
    int i = wm_desktop_find(d, panel);
    if (i < 0) return false;
    if (d->m[i].fg == panel) d->m[i].fg = WM_NO_PANEL;
    else bg_remove(&d->m[i], panel);
    return true;
}

bool wm_desktop_foreground(WmDesktop *d, int monitor, int panel, int *dropped) {
    if (dropped) *dropped = WM_NO_PANEL;
    if (!valid(d, monitor) || panel == WM_NO_PANEL) return false;
    if (d->m[monitor].fg == panel) return true;
    wm_desktop_remove(d, panel);
    WmMonitor *m = &d->m[monitor];
    if (m->fg != WM_NO_PANEL) {
        int out = bg_push(m, m->fg);
        if (dropped) *dropped = out;
    }
    m->fg = panel;
    return true;
}

bool wm_desktop_background(WmDesktop *d, int panel) {
    int i = wm_desktop_find(d, panel);
    if (i < 0 || d->m[i].fg != panel) return false;
    d->m[i].fg = WM_NO_PANEL;
    bg_push(&d->m[i], panel);
    return true;
}

bool wm_desktop_swap(WmDesktop *d, int a, int b) {
    if (!valid(d, a) || !valid(d, b) || a == b) return false;
    if (d->m[a].fg == WM_NO_PANEL || d->m[b].fg == WM_NO_PANEL) return false;
    int t = d->m[a].fg;
    d->m[a].fg = d->m[b].fg;
    d->m[b].fg = t;
    return true;
}

bool wm_desktop_move(WmDesktop *d, int panel, int to) {
    if (d->type != WM_DESKTOP_COOPERATIVE || !valid(d, to)) return false;
    int from = wm_desktop_find(d, panel);
    if (from < 0) return false;
    if (from == to) return true;
    if (d->m[from].fg == panel && d->m[to].fg != WM_NO_PANEL) return wm_desktop_swap(d, from, to);
    return wm_desktop_foreground(d, to, panel, NULL);
}

WmActivate wm_activate_choice(int runningInstances, bool oneMatches, bool newInstanceRequested,
                              bool *limitReached) {
    if (limitReached) *limitReached = false;
    if (runningInstances <= 0) return WM_ACTIVATE_LAUNCH_NEW;
    if (oneMatches || !newInstanceRequested) return WM_ACTIVATE_RESTORE;
    if (runningInstances >= WM_MAX_APP_INSTANCES) {
        if (limitReached) *limitReached = true;
        return WM_ACTIVATE_RESTORE;
    }
    return WM_ACTIVATE_LAUNCH_NEW;
}
