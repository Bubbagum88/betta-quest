# Betta Home: how a frame is built

For anyone changing `xr-home`. Written from the code on `lineage`. The numbers
quoted are from one headset run (r511, Monado drop15): Home ran at 29 to 36 fps
with 14 to 17 ms of CPU work per frame and about 25 ms of GPU time, against a
13.9 ms budget at 72 fps. **The cause is not yet found**; the switches and
timing below exist to find it.

## Two threads, two languages
- **Java render thread** (`HomeRenderer`): owns the GL context (made in native
  code), each panel's `SurfaceTexture`, the virtual displays that Betta's views
  and app windows draw on, and touch delivery. Every loop it latches new
  surface frames (`updateTexImage`, noting which panels changed by timestamp),
  then calls `nativeFrame`, then turns the returned pointer state into touches.
- **Native** (`home.c`, `env.c`): the OpenXR session and everything drawn.
  Written from the OpenXR spec and Khronos headers only; the only extensions
  required are `KHR_android_create_instance` and `KHR_opengl_es_enable`.

## One frame in `frame()`
1. `xrWaitFrame` (pacing), `xrBeginFrame`.
2. Input: `xrSyncActions`, per hand the trigger, aim pose and grip pose. A hand
   with no controller points with hand tracking if offered; with neither, head
   gaze with a 1.5 s dwell click. The pointer picks the nearest panel its ray
   meets (`ray_panels`).
3. The room: one projection layer drawn per eye into `eye[i]` (dome from
   `env.c`, or a grid when no dome). It is a plain RGBA8 image, cleared each
   frame.
4. The panels: one quad layer each (`MAX_PANELS` 16). A panel is copied from its
   OES texture into its swapchain image **only when its surface has a new
   frame, the cursor on it moved, or the swapchain is new or resized**;
   otherwise the last released image is submitted again.
5. The overlay: a second projection layer, submitted **after** the quads, holds
   only the lasers and controller outlines, so a panel never hides them. It has
   its own swapchains, cleared to transparent, premultiplied alpha.
6. `xrEndFrame` with the layers in that order: room, quads, overlay.

Home can also run as an overlay session over a running app (`XR_EXTX_overlay`):
then there is no room layer and the clear colour is transparent.

## Space and pointers
`LOCAL` reference space with a fixed 1.6 m eye height (Monado's STAGE has no
floor); `recenter()` moves the origin to the head's position and yaw when the
session becomes focused and on "Reset view". Input is ignored unless the session
is FOCUSED: when another client has the focus Home's session goes to SYNCHRONIZED
(kept, not drawn) and returns when that client ends. Home ends its session only
when its activity is destroyed.

## Panel size
A window of W pixels covers W / PPD degrees whatever the distance; PPD is
`ro.ovr.displaydensity`, else 16 (`PanelGeometry`). Betta's own screen can be
supersampled: `persist.betta.home.ss` 1 to 3 gives it that many times the pixels
and density at the same angular size (windows and the keyboard are not scaled).

## Switches (read at start; `adb shell setprop <name> <value>`, then restart Home)
| property | effect |
| --- | --- |
| `persist.betta.home.ss` | supersample of Betta's screen, 1 to 3 |
| `persist.betta.home.env` 0 | no dome, the plain grid |
| `persist.betta.home.overlay` 0 | lasers and controllers drawn in the room layer, no second layer |
| `persist.betta.home.eyescale` N | room and overlay images at N percent, 25 to 100 |
| `persist.betta.home.overlayscale` N | overlay image at N percent of that |

The native ones are logged once as `switches:`.

## Measuring
- Native, once a second, tag `BettaHome` (grep `prof`): `prof N frames: wait,
  input, locate, room, panels, overlay, end, acquire, work` as average/worst ms.
  `wait` is pacing, `acquire` is waiting for a swapchain image (a GPU or
  compositor stall shows there), `work` is `xrBeginFrame` to the end of
  `xrEndFrame`.
- Java: `prof java`: the texture latch and the whole `nativeFrame`.
- Monado's own stats: `/dev/q1track/frametimes` (present fps, app and
  compositor CPU/GPU ms), also shown in the controller test panel.

## Controller test
`ControllerTestContent` reads `/dev/q1track/poses` (seqlock file, layout in
`TrackState`) and walks through each control, showing raw button bits and
saving `controller-test.txt` under the app's external files directory.

## Stock arrangement: Library, dock and screens on separate panels

With the default (Stacked) layout Home shows what stock Betta shows under
VrShell, built from the same feature classes as `main`:

- main panel: the Library (`LibraryFeature`, restored from `main`) with its
  search, filter, sort and "Meta's Library" switch;
- the dock: main's `DockBar` along the bottom of the main panel, in the same
  ShellScreen as the Library (one surface, as stock Betta shows it; isaac
  2026-12-16). `HomeRenderer.setDock` (a separate dock panel) is no longer used;
- Settings, Quick settings, Notifications and Profile: each its own panel in
  front of the main one, opened from the dock (`HomeRenderer.toggleScreen`),
  closed by its control bar or by pressing the same dock button again.

`HomeScreens` (app module) wires the features and the link router. The other
layouts (Classic, Navigator) keep everything on the one main panel because
they draw their own dock. Tested: compiled by CI only; not seen on a headset.

### Stock look details (PR after 159)

- The main panel has no top bar of its own; Betta's screen fills it.
- Every control strip uses stock Betta's colours (light E2E8F0 strip, slate text, round
  minimise, red close) with the resize grip at the right end. Betta's own screen has no
  close (Home is the HOME app; leaving it drops to Lineage's flat launcher); its round
  button opens the keyboard for the app window last pointed into.
- The dock bar has no "Dock" heading and takes only its own height under the Library.
- Every panel quad has rounded corners: the copy shader makes the image transparent
  outside a rounded rectangle (radius 12/552 of the width, v50's 12 dp corner on a 552 dp panel, at most half the height, so a
  strip is a pill) and the quad is submitted with source alpha.
- The app menu card is the ContextMenuFeature card with no popup shadow.
- The controller test opens only with the intent extra
  (`adb shell am start -n io.github.bubbagum88.betta/io.github.bubbagum88.questshell.HomeActivity --ez controller_test true`);
  its "Back to Betta" button shows while it is up.
- Anonymous941's dock icon highlight fix from main (b96ddac) is included.
