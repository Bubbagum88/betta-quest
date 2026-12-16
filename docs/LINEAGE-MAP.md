# Betta on LineageOS: what each part needs, and where the decomp covers it

This page ties three things together for the Lineage build of Betta:

1. what Betta needs from the system (read from this repository's source),
2. what did that job on Meta's firmware, and which quest1-DECOMP spec or map
   describes it (so nobody has to re-read Meta's code to find out), and
3. what does it on Lineage, who owns that piece, and how far it is.

[LINEAGE-PORT.md](LINEAGE-PORT.md) says which Betta modules carry over. This
page is the layer underneath: the system services those modules stand on.
Nothing here has been tried on Lineage unless a row says so.

Decomp paths are in [quest1-DECOMP](https://github.com/Bubbagum88/quest1-DECOMP)
on `main`. "Lineage thread" means the device bring-up work
(`lineage_device_oculus_monterey`, PRs #19 and #20 and the test images).

## The stack, bottom to top

```
 Betta screens (core, feature-*)             plain Android views
 Betta Home (xr-home)                        OpenXR app: room, panels, pointer
 ── OpenXR ─────────────────────────────────────────────────────────────────
 Monado runtime + compositor                 replaces VrDriver + vrapiserver
 ── pose, buttons, camera frames ──────────────────────────────────────────
 Meta trackingservice (for now)              replaced later by Basalt + constellation
 Meta vendor HALs: sensors, iad, composer ext, clocks
 ── kernel: syncboss, camera_v2, mdss (GPL, Meta's published source) ──────
 LineageOS 17.1 (Android 10)
```

## 1. Layer map

Status words: **works** (seen on the headset), **in progress**, **specced**
(the decomp describes it well enough to write), **open** (nobody has it yet).

| Layer | What it does for Betta | On Meta's firmware | Decomp coverage | On Lineage | Status |
| --- | --- | --- | --- | --- | --- |
| Kernel drivers | Cameras, SyncBoss (IMU, controllers), panels | Meta's kernel, GPL | `research/meta-os/lineage-decomp-coverage.md`; kernel source is public | Same kernel, byte-identical | **works** (SyncBoss streams 1 kHz, 4 camera nodes, test 21) |
| SyncBoss protocol | Controller buttons, IMU, LEDs, pairing | `vendor.oculus.hardware.sensors@1.0` HAL | `research/meta-os/specs/syncboss-protocol.md` | Meta's HAL runs; nothing reads it yet (`syncboss_stream0 is full`) | **in progress** (Lineage thread) |
| Tracking cameras | Head and controller pose | same HAL, `ICameraProvider`; `cameramuxmodeservice` | `specs/tracking-camera-capture.md`, `research/tracking/tracking-map.md`, `specs/interfaces/display-camera-services.md` | Meta's HAL runs | **in progress** |
| 6DoF tracking | Pose for Home's room and pointer | `trackingservice` + `libtrackingengines.so`; clients get a shared-memory block + socket through `ITrackingService` | `specs/interfaces/vrdriver-runtime.md` section 3, `research/tracking/binary-survey.md` | Test 22 bootlooped (Meta's `libosutils` shadowed vendor copies); test 23 = private lib folder. Quest1-SteamOS ran the same service on Linux with binder stubs ("Path M") | **in progress** (Lineage thread) |
| OpenXR runtime | Everything `xr-home/src/main/cpp/home.c` calls | VrDriver (`libvrruntimeservice.so`, `libvrapiimpl.so`), `runtimeipcbroker`, `vrapiserver` | `specs/interfaces/vrdriver-runtime.md` sections 2, 4, 7 | Monado. Upstream Monado on Android is 3DoF Cardboard only; Quest1-SteamOS has a Quest 1 Monado driver on Linux | **open** |
| OpenXR loader | How Home finds the runtime | `libopenxr_forwardloader.oculus.so` | `lineageos-meta-vr-stack.md` | Khronos loader, already in `xr-home` (1.1.65) + Monado's runtime broker or `active_runtime` | carries over |
| Compositor display path | Getting frames to both panels with lens and colour correction | VrDriver compositor: own EGL surface from `SurfaceComposerClient::createSurface`, front-buffer, CAC in display hardware | `specs/display-cac-and-compositor-surface.md` | Monado compositor needs the same surface trick and the lens numbers (verified against our copy) | **specced**, not written |
| Refresh rate, GPU priority | Smooth frames | `vendor.oculus.hardware.graphics.composer@1.1` (refresh rate, kgsl priority grant) | same spec, "Meta composer extension" | Meta's vendor HAL is in the image; Monado can call it or the kgsl ioctl directly | **specced** |
| Lens distance (IPD) | Correct eye separation | `sensors@1.0-iad` reads the PMIC ADC + `/persist/IPD_*` | `tracking-map.md` section 1, `specs/interfaces/display-camera-services.md` | HAL runs on Lineage | **specced** |
| Guardian | Boundary in Home | Guardian app + trackingservice | `specs/guardian-boundary.md`, shell spec 45 | Monado has none: new code in Home or the compositor | **open** |
| 2D apps in VR | Betta's panels, other apps' windows | VrShell `DisplayResolverService` + `VrDesktopService` + a patched `ActivityStarter` | `meta-framework-map.md` "How a 2D app gets a panel"; shell specs 43, 47 | Home already makes its own `VirtualDisplay`s and launches onto them (root helper). Launches *other* apps start (links, notifications, share sheets) land on display 0, which nobody sees (see section 2.1) | **in progress** in Betta; framework hook **open** |
| VR vs 2D app | Library sorting, launch routing | `ActivityInfo.oculusActivityType` (framework patch) | `meta-framework-map.md` "How an app is classed" | Package-manager queries on `com.oculus.intent.category.VR` + the old Gear VR metadata. `Catalog.java` already does the first; no framework change needed | carries over |
| VR app hand-off | Opening a game from Library and coming back | VrShell + runtime focus (`vrfocusserver`) | shell specs 29, 35, 44 | Monado keeps one active session: the last to begin is visible and focused, Home drops to SYNCHRONIZED (kept, not drawn) and returns to VISIBLE and FOCUSED when that app ends; swapchains survive (read from Monado's source by the Monado thread, not headset-tested). Home never ends its session on pause, only on destroy, and ignores input unless FOCUSED. | **in code, untested on a headset** |
| Input to 2D panels | Pointer and keyboard into apps | `InputManager.injectInputEvent` + `setDisplayId` (VrDesktopContainer) | `meta-framework-map.md` step 6, shell spec 39 | Same calls, from Betta's root helper | carries over (needs su, section 2.3) |
| Keyboard | Typing in panels | VrShell keyboard | shell specs 30, 38 | Home's own keyboard panel | carries over |
| Foreground app | Dock recents, "running" dot | `com.oculus.os.ActivityManagerUtils`, foreground broadcasts from VrDriver | `vrdriver-runtime.md` section 5 | `ForegroundApp.java` uses `registerProcessObserver` (needs `SET_ACTIVITY_WATCHER`) | check on Lineage (section 2.2) |
| Notifications | Notification panel, toasts | SystemUX + `notification_proxy` | shell spec 13, `map/component-facts.md` | `NotificationListenerService`; access can be pre-granted in the image | carries over |
| Quick settings toggles | Mic mute, do not disturb, hand tracking | `oculuspreferences` (`settingsserver`) | `research/shell/specs/14`, `ipc-interfaces.md` | Do not disturb: Android's `NotificationManager`. Mic mute: `AudioManager`. Hand tracking: nothing yet | rewrite against Android APIs |
| Controller pairing | Settings > Controllers | `pairing_ctl` tool | shell spec 21 | Needs a SyncBoss-side pairing call; protocol spec lists the commands | **open** |
| Button remapping | Settings > Buttons | `controller_key_mapping` preference read by Meta's input path | shell spec 21 | Our controller input path has to read a mapping | **open** |
| Captures | Photo/video, Files | `com.oculus.horizon` media service (`START`/`STOP`/`TAKE`) | `specs/interfaces/horizon.md`, shell spec 22 | The compositor has to offer capture | **open** |
| Telemetry switches | Settings > Privacy | `oculuspreferences` | shell specs 09, 10 | Not needed: no Meta telemetry in the image. Hide the page | drop |
| Boot animation, Meta services | | `vr_bootanimation`, OCMS, Horizon, telemetry | `map/native.md`, `map/system-apps.md` | Left out of the image on purpose | drop |

## 2. Gaps the map shows

### 2.1 Other apps' launches go to an invisible screen

On stock, Meta's `ActivityStarter` hook sends every 2D launch to VrShell,
which puts it on a panel. Lineage has no such hook, so a link opened from a
notification, a share sheet or an app's own "open in browser" starts on
display 0. Betta Home only catches launches it makes itself.

Two ways to close it:

- **Framework hook (recommended).** The same one call site in
  `ActivityStarter` plus a small resolver that asks a bound service (Betta)
  for a display, written from `meta-framework-map.md` steps 1 to 7. It lives
  in our Lineage `frameworks/base` fork, not in Betta. Betta implements the
  service side. This is the only framework change Betta needs.
- **Watch display 0 and move tasks.** Root helper watches for tasks on
  display 0 and moves them (`am display move-stack`). No framework change,
  but racy and visible.

### 2.2 Permissions Betta asks for, and who grants them on Lineage

Betta is planned as a priv-app with its own key (decided 2026-12-15, so it
keeps updating from GitHub releases). On Android 10 that means:

| Permission | Level | Granted to a priv-app with its own key? |
| --- | --- | --- |
| `REAL_GET_TASKS`, `PACKAGE_USAGE_STATS` | signature\|privileged / appop | Yes, if listed in the image's `privapp-permissions` XML |
| `SET_ACTIVITY_WATCHER` | check the AOSP 10 protection level before relying on it | If signature-only, `ForegroundApp.watch` fails and recents stop updating; fall back to `UsageStatsManager` events |
| `INTERNAL_SYSTEM_WINDOW`, `INJECT_EVENTS` | signature | No. That is why the root helper exists |

When the image sets `ro.control_privapp_permissions=enforce` (stock does;
our test images left it out, so check the final build), a priv-app asking
for a privileged permission that isn't listed stops the device from booting. The
list must come from the APK (as `magisk/build-zip.sh` does) and be updated
whenever the manifest changes.

### 2.3 `su` on Lineage 17.1

LineageOS stopped shipping its su addon with 17.1, so "Lineage's su addon"
is not an option; the image would need Magisk. Smaller and safer: a tiny
init-started helper with its own SELinux domain that does only what
`RootHelper.java` does today (launch on a display, inject touch, key and
text) and only for Betta's uid. Betta's own key keeps working, nothing else
on the headset gets root, and Betta never needs `su`. This is a device-tree
change plus one client class in Betta. Section 3 grows this into the root
service Settings uses.

## 3. Betta Settings as the system's settings, with root

The goal (the maintainer, 2026-12-15): on Lineage, Betta's Settings is the
settings system, it has root access, and it takes over QuestEnhancer's jobs.
QuestEnhancer itself stays on stock firmware; on Lineage there is no Meta
code to hook, so what is left of its jobs are plain settings.

### How Settings gets root

Settings needs root for things Android's APIs don't offer (LED, fan,
boot logo, USB networking, adb port). Two ways, both keep Betta on its own
key and updatable from GitHub releases:

- **A Betta root service in the image (recommended).** Started by init as
  root in its own SELinux domain, it answers only Betta's uid over a socket
  and takes named actions (`led.set`, `fan.mode`, `adb.port`, `usb.net`,
  `launch`, `touch`, and so on), each checking its arguments. This replaces
  both the root helper (section 2.3) and `su`. The rules for what root can
  do live in one file the device tree ships and tests can read, and nothing
  else on the headset gets root.
- **Magisk + `su`.** What Betta does on stock today (`core/.../Root.java`).
  Any root command works, but Magisk has to be added to every image and
  every app the user grants root can do anything.

Either way, Betta's Settings code calls one `RootActions` interface, so the
Settings pages don't care which one is behind it, and stock keeps `su`.

Android's own Settings app stays installed: many apps open its pages by
intent (`android.settings.WIFI_SETTINGS` and the rest). Betta can handle the
common ones itself later by declaring the same intent filters.

### QuestEnhancer's jobs on Lineage

From QuestEnhancer's catalog (`app/src/main/assets/catalog/tweaks.json`) and
its fixes list, at `3e1bbee`:

| QuestEnhancer job | On Lineage | Where it goes |
| --- | --- | --- |
| Meta OS updates off (`os-updates`) | No Meta updater in the image | Drop. Lineage's own Updater: a switch in Betta Settings |
| Meta app auto-updates blocked (fix 08) | No OCMS | Drop |
| Status LED (fix 09, `questled`) | Same LED hardware (kernel) | Betta Settings, through root actions |
| Display brightness (fix 12) | Android brightness setting | Betta Settings, `Settings.System` (no root); check the panels' range |
| Fan control | Kernel auto control works (~1950 rpm); a user control is on the Lineage wishlist | Betta Settings, root action on the fan's `pwm1` |
| Wireless adb on a fixed port (fix 01) | `persist.adb.tcp.port` | Already in Betta (`AdbSection`) |
| Pair controllers (`pairing_ctl`) | Meta's tool is absent | Needs SyncBoss pairing in our input stack (section 1) |
| Hand tracking v56 | Depends on trackingservice | Later, with the Lineage tracking work |
| Passthrough colour (fix 10) | Needs passthrough in our compositor | Later |
| Wired Steam Link (fix 13) | USB networking (`sys.usb.config`) | Betta Settings, root action; check Lineage's USB HAL (disabled in the test images) |
| Boot logo (fix 05) | Lineage's boot animation | Device tree first; a user logo is a root action writing the animation file once a path is chosen |
| Charging sound (fix 11) | AOSP charging sound | Betta Settings, root action for a custom file |
| 90 Hz panel mod | Boot image timing | Kernel/device tree, not Betta |
| Library tiles | Betta's own Library | Already Betta's |
| Dock pins, accountless Library, hidden settings (QE hooks) | No Meta shell | Drop: Betta's own dock and Library |
| Cast fix (fix 07) | No Horizon casting | Drop; casting on Lineage is open |
| Chats crash loop (fix 02), Developer options crash (fix 03) | Stock firmware problems | Drop; check Developer options opens on Lineage |
| Cleanup after uninstall (fix 15) | | Same rule for Betta: its data stays in its own folders; the root service is part of the image |

## 4. Engineering practices: what this repo does well and what to fix

Checked against the source on `main` (fb30e15).

Already right:
- Features are separate Gradle modules behind `ShellHost`, so the Lineage
  build can drop or swap one without touching the rest.
- `minSdk`/`targetSdk` 29 matches the platform (Android 10).
- Unit tests run in CI (`testDebugUnitTest`), signing secrets stay out of
  the repo, the root helper checks the peer uid, serves one client and
  exits.
- `allowBackup="false"`.

To fix (each a small, separate change):

1. **Releases are debug builds.** CI runs `assembleDebug` and the release
   build type reuses the debug signing config, so every published APK is
   `debuggable`. A system shell that can drive a root helper should ship a
   release build (`assembleRelease`, signed with the release key, debuggable
   off). Keep debug builds as CI artifacts only.
2. **The Lineage build lives on the `lineage` branch** (the maintainer's
   choice, 2026-12-15). To keep it from drifting: merge `main` into
   `lineage` often (never the other way round wholesale), land fixes that
   both builds need on `main` first, and keep Lineage-only changes in
   their own files where possible (new classes beside the Meta ones, not
   edits inside them), so the merges stay small.
3. **The Lineage branch drops the VrShell panel services.** `PanelService`
   and `ContextMenuPanelService` are exported with no permission. On stock
   VrShell needs that; on Lineage nothing should bind them, so the `lineage`
   branch removes them.
4. **Run lint in CI** (`lintDebug`, warnings as a report, errors failing the
   build). Only `ExpiredTargetSdkVersion` is turned off today, but lint never
   runs.
5. **A smoke test on Android 10.** An Android 10 (API 29) emulator in CI can
   start `MainActivity` and walk the screens on every PR. It can't test VR,
   but it catches crashes in the parts Lineage shares with stock.
6. **Home needs a fallback.** When Betta Home becomes the HOME activity,
   keep Trebuchet installed at lower priority so a crash in Home still
   leaves a launcher.

## 5. Order of work

Each step is small and leaves both builds working.

1. Betta: create the `lineage` branch from `main`; on it, drop the panel
   services, the `systemux` flavor and the Magisk module, and make CI build it.
2. Betta: release builds in CI (item 4.1), lint (4.4).
3. Lineage thread: trackingservice up (test 23), then Monado with Quest 1
   display output. Run `xr-probe` on it.
4. Betta: Home runs as an app on Lineage; then as HOME.
5. Device tree: Betta as priv-app with its permission list; the Betta
   root service (section 3) instead of `su`.
6. Betta Settings: a `RootActions` interface, then QuestEnhancer's jobs
   from section 3 one at a time (LED, fan, brightness first).
7. Lineage `frameworks/base`: the 2D launch hook (2.1); Betta serves it.
8. Quick settings on Android APIs; pairing and remapping once SyncBoss input
   is ours; captures once the compositor offers them.
