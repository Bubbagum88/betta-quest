# Betta Home: how a frame is built

For anyone changing `xr-home`. Written from the code on `lineage`.

**Frame rate, as far as it has been measured** (13.9 ms budget at 72 fps):

| When (2026) | Run | Clocks | Result |
| --- | --- | --- | --- |
| before 12-16 05:44Z | r511, Monado drop15 | Lineage defaults (not read during the run) | 29 to 36 fps, 14 to 17 ms CPU, about 25 ms GPU |
| 12-16 about 17:54Z | r617, floors set by hand | big 1574, little 1478, GPU 596 MHz minimum | 72.0 fps, 0 slipped, worst 15.2 ms, app GPU 9.1 ms (was 17), Home CPU work 2.7 ms (was 13 to 14) |
| 12-19 | project note, build not recorded | not recorded | 43 to 60 fps |

The 25 ms figure predates the discovery that Lineage leaves the big cores at
300 MHz and the GPU at 257 MHz during VR. With clock floors the same headset
held 72 fps, so the first explanation for any drop is **clocks, not Home's
drawing**. That is an inference for r511 (its clocks were not read), and the
12-19 figure is unexplained. The floors are meant to come from the image's
`vrperf` service; whether the current image has a working one has not been
checked (its first version failed to keep the big-core floor on tester-3).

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
- Native, right after it: `prof gpu: room, panels, overlay` as average/worst GPU
  ms per pass (EXT_disjoint_timer_query, read 4 frames late so nothing stalls;
  `(disjoint)` means the GPU clock changed that second, `n/a` that the driver has
  no timer queries), then `redraws N (per frame) M Mpx`: how many panel copies
  ran and the pixels they wrote. The CPU `prof` numbers only time queueing the
  calls; these say which pass a GPU regression is in.
- Java: `prof java`: the texture latch and the whole `nativeFrame`.
- Monado's own stats: `/dev/q1track/frametimes` (present fps, app and
  compositor CPU/GPU ms), also shown in the controller test panel.

### Finding why Home is below 72 fps

Do the steps in order and stop at the first one that explains the numbers. Each
needs a Lineage image on slot B that contains Betta Home and Monado. Wear the
headset during every capture: off the head it sleeps and the numbers mean
nothing. The commands are for PowerShell.

**Step 1, read only: is the floor service working?**

```
cd E:\Projects\quest1-root-project\tools\platform-tools
.\adb devices
.\adb -s 1PASH9A44Q9415 shell getprop sys.lineage.vrperf
.\adb -s 1PASH9A44Q9415 shell pm path io.github.bubbagum88.betta
.\adb -s 1PASH9A44Q9415 shell "su -c 'grep . /sys/devices/system/cpu/cpu4/cpufreq/scaling_min_freq /sys/devices/system/cpu/cpu0/cpufreq/scaling_min_freq /sys/class/kgsl/kgsl-3d0/devfreq/min_freq /sys/class/kgsl/kgsl-3d0/devfreq/cur_freq'"
```

Working floors read `floors`, at least 1574400 (cpu4), 1478400 (cpu0) and
596000000 (GPU). An empty `sys.lineage.vrperf` means the service is not running.
A `pm path` under `/data/app` means a sideloaded Betta is running instead of the
image's.

**Step 2, read only apart from clearing the log: capture 30 s in Home.**

```
cd E:\Projects\quest1-root-project\tools\platform-tools
.\adb -s 1PASH9A44Q9415 logcat -c
Start-Sleep -Seconds 30
.\adb -s 1PASH9A44Q9415 logcat -d -s BettaHome:I
.\adb -s 1PASH9A44Q9415 shell cat /dev/q1track/frametimes
.\adb -s 1PASH9A44Q9415 shell "su -c 'grep . /sys/devices/system/cpu/cpu4/cpufreq/scaling_cur_freq /sys/class/kgsl/kgsl-3d0/devfreq/cur_freq'"
```

72 fps with working floors: nothing to fix in Home. Below 72 with low clocks:
step 3. Below 72 with working floors: step 4.

**Step 3, writes until the next reboot: set the floors by hand.** No reboot.
Then repeat step 2.

```
cd E:\Projects\quest1-root-project\tools\platform-tools
.\adb -s 1PASH9A44Q9415 shell "su -c 'echo 1574400 > /sys/devices/system/cpu/cpu4/cpufreq/scaling_min_freq; echo 1478400 > /sys/devices/system/cpu/cpu0/cpufreq/scaling_min_freq; echo 596000000 > /sys/class/kgsl/kgsl-3d0/devfreq/min_freq'"
```

Undo (the values measured before the floors, on 12-16):

```
cd E:\Projects\quest1-root-project\tools\platform-tools
.\adb -s 1PASH9A44Q9415 shell "su -c 'echo 300000 > /sys/devices/system/cpu/cpu4/cpufreq/scaling_min_freq; echo 300000 > /sys/devices/system/cpu/cpu0/cpufreq/scaling_min_freq; echo 180000000 > /sys/class/kgsl/kgsl-3d0/devfreq/min_freq'"
```

72 fps now: the fault is the image's `vrperf` service, not Home.

**Step 4, writes a setting that survives reboot: bisect the passes.** Only with
working floors. One switch at a time: set it, restart Home, repeat step 2, set
it back. The first block below is the overlay test.

```
cd E:\Projects\quest1-root-project\tools\platform-tools
.\adb -s 1PASH9A44Q9415 shell "su -c 'setprop persist.betta.home.overlay 0'"
.\adb -s 1PASH9A44Q9415 shell am force-stop io.github.bubbagum88.betta
.\adb -s 1PASH9A44Q9415 shell am start -a android.intent.action.MAIN -c android.intent.category.HOME
```

Set it back with the same block, using `overlay 1`. The other switches are
`persist.betta.home.env 0` (undo `1`) and `persist.betta.home.eyescale 70`
(undo `100`). The log's `switches:` line shows what Home actually read.

Reading the result:

- `prof gpu: room, panels, overlay` times **only Home's own drawing**. The cost
  of the compositor warping an extra layer is not in it; compare the compositor
  GPU time in `/dev/q1track/frametimes` between the two runs. A small `overlay`
  number therefore does not clear the second projection layer.
- `room` large: the dome shader runs on every pixel of both eyes. Confirm with
  `env 0`.
- `panels` large with a high `redraws` count while nothing moves: a panel's
  surface timestamp is changing without need. Find which view is redrawing.
- All passes small but `acquire` high: Home is waiting on the runtime, so look
  at Monado.

Send back the output of every block. A default changes only once a capture shows
it holds 72 fps.

### Input path: clicks reach the panel (audited in code 2026-12-30)

The pointer-to-click path is complete on `lineage`; a "clicks do nothing"
report is a headset-confirmation question, not a missing path. The chain:
native OpenXR input → `ray_panels` (nearest hit by `wm_pick_best`, spec 39 §3's
"highest-scoring hit wins") → `nativeFrame` returns `hitPanel, u, v, pressed` →
`HomeRenderer` turns it into a `MotionEvent`. Delivery is standard: the shell,
dock and control-bar panels dispatch through `getWindow().getDecorView()
.dispatchTouchEvent`; app windows go through the root helper's
`injectInputEvent` with `SOURCE_TOUCHSCREEN` and `setDisplayId`. To tell "the
click never arrived" from "it arrived and the app ignored it", grep the per-
press log line: `adb logcat -s BettaHome:I | grep 'click'` prints
`click down/up panel N (…) at x,y` for every press delivered. No line on a
press means the native side saw no hit (ray/focus); a line with no UI reaction
means the view under (x, y) did not handle it.

## Controller test
`ControllerTestContent` reads `/dev/q1track/poses` (seqlock file, layout in
`TrackState`) and walks through each control, showing raw button bits and
saving `controller-test.txt` under the app's external files directory.

## Stock arrangement: Library, dock and screens on separate panels

Home always shows this arrangement (the old one-panel launcher, every feature
stacked on one screen as the Classic and Navigator layouts drew it, was removed
from Home; those layouts remain for the flat app), built from the same feature
classes as `main`:

- main panel: the Library (`LibraryFeature`, restored from `main`) with its
  search, filter, sort and "Meta's Library" switch, 800 x 500 px like stock's
  `#main` (spec 17 capture: "resizes #main to 800x500"; `setMainSize`), with
  "Library" on its control bar (`setMainTitle`);
- universal bar panel (`HomeRenderer.setDock`): main's `DockBar` alone on its own
  799 x 68 px panel, placed as VrShell places its taskbar: right in front of the
  user, 0.7 m out and 0.42 m below the eyes, tilted 21.8 degrees to face up at them
  (`BAR_DIST`, `BAR_BELOW_EYES`, `BAR_PITCH_DEG`; constants of libshell's taskbar
  placement, which is which inferred from their values). Same pixels per degree
  as the Library, so it is smaller in metres. Never part of the Library panel;
- bar grab handle (`HomeRenderer.addBarHandle`): a 96 x 8 px light pill, its own
  panel 12 mm under the bar at the bar's tilt. Trigger on it moves the bar;
- app window list (`HomeRenderer.showAppWindows`, `AppWindowList`): tapping a bar tile whose
  app has open windows opens stock's app menu instead of launching: a 216 dp wide panel on the
  bar's own plane just above its top edge, height wrapping its rows (one per window: icon, name,
  Open/Hidden), all corners 20 dp, theme from `Themes.current`. A row restores a hidden window
  or hides a shown one and closes the list; the bar tile again or Back closes it. From the decomp
  reading (PR 101): width, wrapping height, row meaning, tap rule. Betta's own choices: 48 dp
  rows, the fonts, closing after a tap, no close sound yet. Betta Home allows one window per
  app, so today's list has one row. Tested: `AppWindowRulesTest`; the panel is compiled by CI
  only, not seen on a headset.
- bar drag (`HomeRenderer.startBarDrag`, spec 60 section 5): the bar's hold timer calls it while the
  pointer is still pressed. The pressed tile's touch is cancelled on the bar; the app's icon follows
  the pointer on a passive panel (drawn on top, never hit, so the ray sees through it); for a removable
  app a drop layer opens on the bar's plane, bar width + 140 dp wide, 286 dp high, centre 218 dp above
  the bar's, with a "Remove from bar" hint and an icon tint while the pointer is over it. On release
  (or Back) the `BarDragListener` is told `(onDropArea, v)` on the main thread; the bar applies
  `BarActions.dropUnpins`. Tested: compiled by CI only, not seen on a headset. Not done: the tile left
  on the bar is not tinted (that is DockBar's), and no sounds.
- thumbstick scroll: the pointing hand's thumbstick (a vector action, Touch controllers) scrolls the
  panel under the pointer as a mouse wheel (`HomeRenderer.scroll`; in an app window through the root
  helper's `scroll` command). A dead zone of 0.2, then up to 8 wheel lines a second at full tilt, up
  is up (`StickScroll`, Betta's own numbers). Not while a bar or window drag has the pointer. Tested:
  `StickScrollTest`; the rest is compiled by CI only, not seen on a headset.
- Settings, Quick settings, Notifications and Profile: each its own panel in
  front of the main one, opened from the dock (`HomeRenderer.toggleScreen`),
  closed by its control bar or by pressing the same dock button again.

`HomeScreens` (app module) wires the features and the link router.

Recenter: Home recenters its space to the head when the session gains focus,
on Reset view, and when the runtime reports a reference-space change (Monado's
own recenter), so the Library and bar end up straight in front of the head. Tested: compiled by CI only; not seen on a headset.

Grip move: holding the grip (squeeze) while pointing at a window, the Library,
the bar or its handle moves that window with its bar until the grip is let go
(native `out[16]` = squeeze held on the active hand; `HomeRenderer.startGripMove`).

Recenter ring: Monado (drop20) writes `recenter_hold F` (0..1) and
`recenter_seq N` into `/dev/q1track/playspace` while the right Oculus button is
held. Home polls that file every 50 ms (`RecenterSignal`, thread
`betta-home-recenter`) and draws a ring 1 m in front of the head on the overlay
layer: a faint circle with a lit arc for the hold. When `recenter_seq` rises the
ring shrinks and fades over 400 ms (the centering animation). Tested: unit tests
for the parser; the drawing compiled by CI only, not seen on a headset.

### Stock look details (PR after 159)

- The main panel has no top bar of its own; Betta's screen fills it.
- Every control strip (ControlBar, laid out as v50's bar, spec 20) is joined under
  its window with no gap (the window's bottom corners square, the strip's bottom
  corners 20 px) in the newer v50 dark set a stock Quest 1 shows (quest1-DECOMP spec 58):
  0E161B strip, F1F4F7 glyphs, 60 % white name, white 10 % behind a pressed
  button. The default theme, Betta Dark, uses the same set (panel 1C2B33). The strip stays 48 dp (v50's layout
  resource); the capture's 40 px for stock's Library bar is not applied yet. Betta's own screen has no
  close (Home is the HOME app; leaving it drops to Lineage's flat launcher); its round
  button opens the keyboard for the app window last pointed into.
- The dock bar has no "Dock" heading.
- Every panel quad has rounded corners set per edge (`nativeSetPanelCorners`,
  top and bottom radius in image pixels, default 20, at most half the height):
  stock sends window top 20, its bar bottom 20, others all 20 (spec 17 capture).
  The copy shader writes premultiplied alpha, transparent outside the rounded
  rectangle, and each quad is submitted with
  `XR_COMPOSITION_LAYER_BLEND_TEXTURE_SOURCE_ALPHA_BIT`.
- The app menu card is the ContextMenuFeature card with no popup shadow.
- The controller test opens only with the intent extra
  (`adb shell am start -n io.github.bubbagum88.betta/io.github.bubbagum88.questshell.HomeActivity --ez controller_test true`);
  its "Back to Betta" button shows while it is up.
- Anonymous941's dock icon highlight fix from main (b96ddac) is included.
