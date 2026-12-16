# Home's panels and windows: how the code fits together

Written 2026-12-16 for the `lineage` branch, from the code in `xr-home`, `core` and `app` as merged through
PR 125. It describes what the code does; **none of it has been seen on a headset**, and each section says which
spec it follows. Behaviour only; no Meta code. Companion docs: [APP-COMPAT.md](APP-COMPAT.md) (what apps can rely on),
[PANEL-API.md](PANEL-API.md) (the framework-side interface), [framework/README.md](framework/README.md) (the hook patch).

## The pieces

| Piece | Where | Job |
| --- | --- | --- |
| Home activity | `app/.../HomeActivity.java` | The VR activity. Builds Betta's screen, owns the router, pauses app windows in `onPause`, hands launch links to Home |
| Renderer | `xr-home/.../HomeRenderer.java` | Java side of Home: panels, windows, drags, framework API. Runs a render thread; touches views on the main thread |
| Native loop | `xr-home/src/main/cpp/home.c` | OpenXR session, input, panel quads, drag maths, swapchains |
| Panel geometry | `core/.../PanelGeometry.java` (tested) | Pixel, degree and metre arithmetic from spec 47 |
| Betta's screen | `PanelPresentation`, `HomeContent` | The shell UI (dock, Library, Settings) drawn on a virtual display |
| Control bar | `ControlBar.java` | The strip under a window, in the system bar's order: close, minimise, back, centred name, resize grip (spec 20) |
| Keyboard | `Keyboard.java` | Home's own on-screen keyboard (specs 30, 38) |
| Launch links | `ShellLaunchReceiver`, `ShellLinks`, `core/LaunchTarget` | The shell launch broadcast to Home's router (specs 29, 46) |
| Resolver | `DisplayResolverService` | Answers the framework's "which display for this activity" (spec 55) |

## Panels: one idea

Every thing drawn in Home is a **panel**: a surface that an Android `VirtualDisplay` (or the keyboard) draws into,
copied by the native loop into an OpenXR quad layer. A panel has a pixel size, a size in metres, a pose, and a
`used`/`hidden` state in `home.c`. `HomeRenderer.Panel` mirrors it on the Java side and adds what the window
means: which app (`app`), which display (`displayId`), its control bar (`bar`), saved place, resize limits.
The sizes are not fixed quads: a window of W pixels covers W / ppd degrees at any distance (spec 47), with
`ppd` read from `ro.ovr.displaydensity` (default 16). `PanelGeometry` has the arithmetic and a unit test.

## Opening an app window

Two doors, same result: a panel plus a virtual display the app is launched on.

1. **From Home** (dock, Library): `HomeRenderer.openAppWindow(intent)`. If a minimised window for that app exists,
   it is restored; otherwise `newAppPanel` makes the window and its control bar and a root helper starts the
   activity on that display (`RootClient`). VR apps are never windowed (`isVrApp`): they take the headset.
2. **From the framework** (an app started anywhere on display 0, once the hook patch is in the image): the
   framework binds `DisplayResolverService`, which calls `requestFrameworkWindow`; Home makes the window and answers
   with the display id, and the framework launches the app there. Home answers within about 3.5 s or the answer is
   the default display. One window per task; a repeat launch gets the same display back (and restores it if minimised).

Placement: windows go side by side outward from Betta's screen, separated by `GAP_DEG`, with VrShell's
side-by-side rule (spec 47 section 2, read from libshell's layout code): whenever a window is resized or closed,
the windows on each side are packed edge to edge again (`relayout`, `PanelGeometry.packOutward`), so a window that
grows pushes its outer neighbours out and a closed one leaves no hole. VrShell keeps the resized window still and
moves the others, the centre slot included; Betta keeps its own screen still. A window the user moved stays out of
the layout; a minimised one keeps its slot. VrShell's gap is a dp value scaled by layout scale; the number itself
was not read, so `GAP_DEG` (4 degrees, 64 px at 16 ppd) is Betta's. The first size is what
the app asks for (its layout default), else 800x500, clamped by `PanelGeometry.resizeLimits`.
A window's place, size and limits are saved per component (`betta_home_windows` preferences) and used next time.

## The control bar and dragging (spec 20)

The bar is its own panel under the window, same yaw and width, 48 px tall. Its layout follows the v50 system's
control bar (SystemUX's layout resource): borderless buttons at the left, close, minimise, back, then the window's
name centred across the strip. The system also has pin, cast and a "more" menu (not built yet).
**Resizing** works as on the system (spec 47 section 3): grab any of an app window's four corners, within 24 dp
(`PanelGeometry.RESIZE_EDGE_DP`) of both sides, and drag outward to grow it or inward to shrink it; the window
scales about its centre within its resize limits. Betta also keeps a resize grip at the right end of the strip.
While the pointer is in a corner zone, a bright band follows the window's rounded edge at that corner (the
system shows a corner icon; the band is Betta's own), drawn by the panel shader from `nativeSetPanelHandles`. Back sends the Back key to the app on its window's
display (spec 20 makes back an action the window handles). Zones by x position: the three button slots (left 144 px)
are touches sent to the bar's view; the grip (right 64 px) resizes; anything else moves. Move and resize start a **native drag**: while it is active the pointer is captured by the bar plane and the window and bar
are placed from the pose read in the same frame, so a fast hand stays attached. A drag ends on release; the new place is saved,
and a resize makes a new swapchain, resizes the surface buffer and the virtual display.

Minimise hides the window and bar natively (not drawn, not hit) and detaches the display's surface so the app
stops drawing. A slim **tray** panel appears under the dock while any window is minimised, one chip per window;
tapping a chip restores it (opening the app again also restores it). The tray closes when nothing is minimised.

## Pause (spec 43, section 3)

`HomeActivity.onPause` calls `setWindowsPaused(true)`: every app window's display surface is detached;
`onResume` attaches them again (minimised windows stay detached). Whether Android also pauses the activity on a
display with no surface is not confirmed: see the check in PR 125.

## Launch links (specs 29, 46)

`ShellLaunchReceiver` takes `com.oculus.vrshell.intent.action.LAUNCH` and `OVERLAY` from senders holding
`INTERNAL_SYSTEM_WINDOW` (system, platform-signed, root). `LaunchTarget` picks the target (data, `intent_data`, `uri`),
drops the 2D desktop target, and turns `package/class` into `vrdesktop://package/class` and a bare package into its
launcher activity. `ShellLinks` hands it to the router Home set; with no Home running it is dropped and logged.

## The stock layout around the main panel (PR 159)

The main panel (Betta's Library, 1280 px wide, so 80 degrees at 16 px per degree) sits at 1.8 m, centre height 1.4 m.
The dock is its own panel under it (same width, height 100 px) and the keyboard is lower again. Settings, Quick
settings, Notifications and Profile open one at a time on their own panel with a control bar, at 1.5 m directly in
front of the main panel, so they cover it rather than sit beside it. App windows go outward from the main panel's
edge (+/-40 degrees) side by side at 1.9 m, at the main panel's height.

Why they do not collide, by arithmetic: a panel of W pixels covers W / ppd degrees at any distance, so the widest screen
(Settings, 1100 px, 69 degrees) stays inside the main panel's 80, and the dock matches the main panel's width. App
windows start outside that span, and each window's control bar hangs below only that window. `toggleScreen` now also
clamps a screen to the main panel's width, so a future wider screen cannot reach the windows. Not seen on a headset.

## Logs

`BettaHome` (windows, drags, pause, minimise), `BettaShellLaunch` (launch links), plus `ControllerTest` for input.

## Known gaps

No cylinder layout; no shelf in the dock itself (the tray is its own panel); panel apps
(`panel_activity`) open as plain windows; the framework hook is not in any image yet; and everything above awaits
a headset check. The ranked list is in `/mnt/project-files/betta/gap-list-2026-12-16.md`.
