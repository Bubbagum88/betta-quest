# Porting Betta to LineageOS on the Quest 1

Betta was written against Meta's stock v50 firmware: it either runs inside
Meta's VrShell as a panel, or takes SystemUX's place there. On LineageOS
there is no VrShell, no SystemUX and no Meta runtime. The plan for Lineage
(the Quest 1 LineageOS 17.1 port, `lineage_device_oculus_monterey`) is:

```
Betta (the system shell, an OpenXR app)          <- this repository
Monado + our compositor (OpenXR runtime)
Meta's sensors HAL + trackingservice (SyncBoss, cameras, IMU)
LineageOS 17.1 (Android 10)
```

This page says which parts of Betta carry over as they are, which are tied
to Meta's firmware, and what has to be written. Everything here was read
from this repository's source at the commit that adds this file. None of
it has been tried on Lineage yet.

## The short version

- **Betta's screens carry over.** `core/` and the `feature-*` modules are
  plain Android views. They only need a `Context` and a `ShellHost`
  (`core/.../ShellHost.java`), and they get their app list from Android's
  package manager, so they work on any Android 10.
- **Betta Home (`xr-home/`) is already the Lineage shape.** It is our own
  OpenXR app, built on Khronos's open-source loader, that draws a room, a
  pointer and panels, and puts Betta's screen and other apps' windows on
  those panels through Android `VirtualDisplay`s. That is the "flat Android
  in floating windows" layer Lineage needs. It is the part to port first.
- **The VrShell panel path does not carry over.** `PanelService`,
  `PanelSocket`, `PanelLink`, the `systemux` build flavor and the Magisk
  module exist only to live inside Meta's VrShell. On Lineage they are
  left out, not ported.

## Module by module

| Module | Lines | On Lineage | Why |
| --- | --- | --- | --- |
| `core/` | ~4.7k | Carries over, minus the panel files | Screens, pins, recents, routing, storage. `PanelLink`, `PanelSocket`, `PanelEnvironment`, `PanelInput`, `PanelSurfaceDrawer` talk VrShell's panel protocol (spec 17) and are not needed. |
| `feature-library` | ~0.6k | Carries over | App list from `PackageManager` (`Catalog.java`). |
| `feature-dock` | ~0.5k | Carries over | Pins and recents, Betta's own storage. |
| `feature-notifications` | ~0.9k | Carries over | Android's `NotificationListenerService`. |
| `feature-contextmenu`, `feature-dialogs` | ~0.8k | Carries over | Betta's own views. |
| `feature-quicksettings` | ~0.5k | Partly | Clock, battery, volume, Wi-Fi, Bluetooth are Android. Mic mute, do not disturb and hand tracking (`MetaToggles.java`) go through Meta's `oculuspreferences` tool, which Lineage doesn't have. |
| `feature-settings` | ~2.2k | Partly | See "Settings pages" below. |
| `feature-files` | ~0.3k | Carries over | Lists files. Captures are in `/sdcard/Oculus` today; on Lineage that folder is whatever our compositor writes. |
| `feature-sharing` | ~0.2k | Needs a new backend | Asks Meta's Horizon media service (`com.oculus.horizon`) to take photos and videos (`Captures.java`). On Lineage the compositor has to offer capture. |
| `feature-profile` | ~0.2k | Carries over | Account-free already. |
| `feature-destination` | ~0.1k | Drop or rewrite | Meta's destination UI. |
| `app/` | ~2.4k | Partly | `MainActivity` (2D window) and `HomeActivity` carry over. `PanelService`, `PanelActivity`, `ContextMenuPanelService`, `DockBar`, `BettaPanels`, `TooltipLayer` are VrShell panels. |
| `app/src/systemux/` | | Leave out | The `com.oculus.systemux` flavor: stub panel services with Meta's class names so VrShell accepts Betta in SystemUX's place. |
| `magisk/` | | Leave out | Puts Betta in `/system/priv-app` on stock firmware. On Lineage Betta goes into the image from the device tree instead (below). |
| `xr-home/` | ~1.9k | **Port first** | Our OpenXR home. See next section. |
| `xr-probe/` | ~0.2k | Useful as is | Lists what the OpenXR runtime offers. Run it against Monado first. |
| `hidden-api/` | <0.1k | Carries over | Stubs for `IActivityManager` process observer (foreground app). AOSP 10 has it. |

## Betta Home on Monado

What `xr-home/src/main/cpp/home.c` asks of the runtime:

- Loader: `org.khronos.openxr:openxr_loader_for_android:1.1.65`, not
  Meta's. It finds whichever runtime Android has installed, so no change
  is needed to switch runtimes, as long as Monado's Android runtime is
  installed where the loader looks (Monado's runtime broker or the
  `active_runtime` file). Check this with `xr-probe` first.
- Required extensions: `XR_KHR_android_create_instance`,
  `XR_KHR_opengl_es_enable`. Rendering is OpenGL ES.
- Optional: `XR_EXT_hand_tracking` and `XR_FB_hand_tracking_aim`. Home
  turns hand pointing off when they're missing, so it runs without them.
- Reference space: STAGE, falling back to LOCAL when STAGE fails.
- Controller bindings: `/interaction_profiles/oculus/touch_controller`
  (trigger to select, B / Y / menu to go back) and
  `/interaction_profiles/khr/simple_controller` as a fallback. Monado has a
  Touch profile; whether our SyncBoss controller driver reports through it
  is a Lineage-side question.
- Panels: each panel is an Android `SurfaceTexture` drawn as a quad.
  Panel 0 is Betta's own screen, in a `Presentation` on a `VirtualDisplay`
  Home owns. The others are other apps' activities, each on its own
  `VirtualDisplay`, plus a keyboard panel (`HomeRenderer.java`).

So Betta Home needs no Meta extension at all to start. What it doesn't do
yet, and what Lineage will need from it as the system shell:

1. **Be the home.** Today it's an app you open. On Lineage it should be
   the `HOME` activity (and the default), so it is what boots.
2. **Open VR apps.** It launches 2D apps into its own panels. A VR app
   (category `com.oculus.intent.category.VR`, `HomeRenderer.java`) takes
   over the runtime, and Home has to hand the session over and come back
   when the app exits. That depends on how Monado's compositor switches
   clients.
3. **Show Betta's other screens.** Today one panel shows the whole
   `ShellScreen`. Separate dock and Library panels (as in the VrShell
   form) would use the same `VirtualDisplay` + `Presentation` trick.

## Permissions: root helper or platform key

Opening another app on Home's own display needs `INTERNAL_SYSTEM_WINDOW`,
and pointing into it needs `INJECT_EVENTS`. Both are signature-only
permissions in AOSP 10. On stock firmware Betta gets around that with a
small root helper (`xr-home/.../RootHelper.java`) started through `su`.

On Lineage there were two ways. **Decided (the maintainer, 2026-12-15):
keep the root helper**, because Betta must keep updating from GitHub
release APKs.

- **Root helper (chosen).** Nothing changes in Betta. Lineage 17.1 ships
  no `su`, so the image needs one (Magisk or Lineage's su addon).
- **Platform key (not taken).** Signing Betta with the build's platform
  key would give it both permissions and drop the root helper, but an APK
  signed with that key only updates from builds signed with the same key,
  so GitHub release APKs (signed with Betta's own key) would no longer
  install over it.

`privapp-permissions` lists do not grant signature permissions, so
installing Betta as a priv-app with its own key is not enough by itself.

## Settings pages

| Page | Backend today | On Lineage |
| --- | --- | --- |
| Hide/rename, pins, storage, Android's pages, notifications, brightness test | Android | Carries over |
| Wireless adb (`AdbSection`) | Android settings, root | Carries over |
| Telemetry switches (`TelemetrySwitches`) | Meta's `oculuspreferences` | Not needed: Lineage has no Meta telemetry. Hide the page. |
| Button remapping (`ButtonMapping`) | Meta's `controller_key_mapping` setting | Needs our controller input stack to read a mapping |
| Controller pairing (`PairingSection`) | Meta's `pairing_ctl` tool | Needs the SyncBoss/controller side on Lineage |
| Status LED, backlight | QuestEnhancer's `questled` / `qebacklight` tools | Need the same tools built for Lineage, or our own |
| 3D (`StereoSection`) | Betta's own | Carries over |

Pages backed by a tool already say so and show a message when the tool is
missing (`RootSection.missingToolText()`), so on Lineage they degrade to a
message instead of crashing. Hiding them is tidier.

## Meta strings that stay

These are not Meta code, just names Android apps on the Quest use, and
they still matter on Lineage:

- `com.oculus.intent.category.VR`: how most Quest apps mark their VR
  activity. `Catalog.java` lists apps with it.
- `com.oculus.supportedDevices` in the manifest (`quest|quest2`).
- `com.oculus.permission.HAND_TRACKING` and
  `oculus.software.handtracking` in `xr-home`'s manifest (optional).

`MetaShell.java` and `ShellRouter` hand a link Betta has no screen for to
VrShell. On Lineage there is no VrShell; the call catches
`ActivityNotFoundException` and shows why, so it fails safely.

## Putting Betta in the Lineage image

1. Build the normal flavor (`io.github.bubbagum88.betta`), not `systemux`.
2. Add it to the device tree as a prebuilt priv-app (`PRODUCT_PACKAGES`)
   with a `privapp-permissions` XML. `magisk/build-zip.sh` already
   generates that list from the APK's own requests (aapt2); reuse it.
3. Make Betta Home the default `HOME` (or remove Trebuchet), once it can
   act as home (step 1 above).
4. Keep Betta signed with its own release key and include an `su` in the
   image for the root helper (above).

## Suggested order

1. Run `xr-probe` on Lineage once Monado is up: confirms the loader finds
   it and lists its extensions.
2. Run Betta Home as an app on Lineage: room, pointer, Betta's panel, a
   2D app in a panel.
3. Make it the home activity; boot into it.
4. VR app hand-off with Monado's compositor.
5. Settings pages: hide the Meta-only ones, then bring back pairing,
   remapping, LED and backlight as the Lineage input and tool sides land.
6. Captures through our compositor.

## Related

- The specs Betta is written from: quest1-DECOMP `research/shell/specs/`
  (panels 11-17, keyboard 30/38, hand pointing 39, VrShell command
  reference 46).
- The VrShell rewrite plan Betta Home comes from: quest1-DECOMP
  `research/shell/vrshell-rewrite-plan.md`.
- Meta OS specs for Lineage (SyncBoss, display/CAC, tracking cameras,
  Guardian): quest1-DECOMP `research/meta-os/specs/`.
