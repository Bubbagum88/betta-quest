/*
 * Betta window manager: the desktop's monitors and where a launched window
 * goes.
 *
 * Behaviour matches VrShell's desktop (libshell.so Desktop/
 * VrShellDesktopBase.cpp, DesktopView.cpp, PanelAppsManager.cpp; spec 47
 * section 2; notes in docs/vrshell-native-port/CHECKLIST.md). Betta's own
 * code. Pure C, tested on a PC.
 */
#ifndef BETTA_WM_DESKTOP_H
#define BETTA_WM_DESKTOP_H

#include <stdbool.h>

#ifdef __cplusplus
extern "C" {
#endif

#define WM_MAX_MONITORS 3
#define WM_MAX_BG       8
#define WM_NO_PANEL     (-1)

typedef enum { WM_DESKTOP_INVALID, WM_DESKTOP_EXCLUSIVE, WM_DESKTOP_COOPERATIVE, WM_DESKTOP_TABLET } WmDesktopType;
/* Socket words exclusive = 0, cooperative = 1, immersive = 2 (spec 47). */
typedef enum { WM_COOP_EXCLUSIVE = 0, WM_COOP_COOPERATIVE = 1, WM_COOP_IMMERSIVE = 2 } WmCoopState;
/* A launch's target: none (default), into the source's own monitor, or
 * into a monitor other than the source's. */
typedef enum { WM_TARGET_DEFAULT = 0, WM_TARGET_SELF = 1, WM_TARGET_OTHER = 2 } WmTarget;

typedef struct {
    int fg;                 /* foreground panel id or WM_NO_PANEL */
    int bg[WM_MAX_BG];      /* background panels, most recent first */
    int bgCount;
} WmMonitor;

typedef struct {
    WmDesktopType type;
    int count;              /* 1 or 3 (VrShell supports no other count) */
    int defaultMonitor;     /* centre: 0 with one monitor, 1 with three */
    WmMonitor m[WM_MAX_MONITORS];
} WmDesktop;

/* False for a monitor count other than 1 or 3. With 3: 0 left, 1 centre,
 * 2 right. */
bool wm_desktop_init(WmDesktop *d, WmDesktopType type, int monitors);

/* Whether an app in this state may be on this desktop: immersive only on
 * an exclusive or tablet desktop (VrShell: "will be dropped in V38"). */
bool wm_desktop_allows(WmDesktopType type, WmCoopState state);

/* Monitor holding a panel (foreground or background), or -1. */
int wm_desktop_find(const WmDesktop *d, int panel);

/* Where a launch goes. A panel already on a monitor is restored there.
 * Otherwise, on a cooperative desktop: an explicit valid monitor wins;
 * SELF = the source's monitor; OTHER = the monitor after the source's
 * (or, when the source is last, the one before it); DEFAULT = centre.
 * Any other desktop: its default monitor. -1 when SELF/OTHER name a
 * source that is on no monitor. */
int wm_desktop_target(const WmDesktop *d, int panel, int explicitMonitor, WmTarget target,
                      int sourcePanel);

/* Puts a panel in the foreground of a monitor; the panel that was there
 * goes to the front of that monitor's background list (the oldest falls
 * off and is returned in *dropped, else WM_NO_PANEL). The panel is first
 * taken off any other monitor. */
bool wm_desktop_foreground(WmDesktop *d, int monitor, int panel, int *dropped);
/* Moves a foreground panel to its monitor's background. */
bool wm_desktop_background(WmDesktop *d, int panel);
/* Takes a panel off the desktop. The monitor's most recent background
 * panel does not come forward on its own (VrShell leaves that to the
 * caller's flow). */
bool wm_desktop_remove(WmDesktop *d, int panel);
/* Swaps the foreground panels of two monitors; false if either is empty
 * ("Cannot swap with an empty monitor"). */
bool wm_desktop_swap(WmDesktop *d, int a, int b);
/* Moves a panel to another monitor; cooperative desktops only. A panel
 * already in the target's foreground is swapped back to where it came
 * from. */
bool wm_desktop_move(WmDesktop *d, int panel, int toMonitor);

/* ---- launching a panel app ---- */

/* Most instances of one app VrShell keeps; a new-instance launch past
 * this restores an existing one instead. */
#define WM_MAX_APP_INSTANCES 3

typedef enum { WM_ACTIVATE_LAUNCH_NEW, WM_ACTIVATE_RESTORE } WmActivate;

/* VrShell's choice when an app is launched: with no instance running,
 * launch one. Otherwise restore the existing one(s) when one of them
 * already matches the launch (same target), when no new instance was
 * asked for, or when WM_MAX_APP_INSTANCES are running (sets
 * *limitReached when that is the only reason). Else launch a new one. */
WmActivate wm_activate_choice(int runningInstances, bool oneMatches, bool newInstanceRequested,
                              bool *limitReached);

#ifdef __cplusplus
}
#endif
#endif
