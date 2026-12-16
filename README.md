# Betta-Quest

A clean-room, open-source rewrite of Meta's SystemUX, the Quest's system
UI (dock, Library, Settings, Quick Settings, notifications), and step by
step of the VR shell around it, starting with the Quest 1 on firmware v50.
Betta isn't a launcher app: it's meant to **be** the system, replacing
Meta's SystemUX one part at a time. It also takes over the settings and
tweaks that [QuestEnhancer](https://github.com/Bubbagum88/QuestEnhancer)
adds to Meta's shell today. Modular, community-built, accountless, no
telemetry.

> **Status: early alpha, for testers.** The latest build (0.37) compiles
> and passes its automated tests, but **none of 0.37 has been run on a
> headset yet**. Betta's panel inside VrShell may still be blank. Don't use
> it as your everyday system. Reports, with logs, are very welcome.

## What it is, and what it isn't

- **Our own code, written from scratch.** It contains no Meta code or
  binaries, and none may be added: this repository is public (GPL-3.0).
  Features are written from behaviour specs (clean room), not from Meta's
  code.
- **Accountless.** The app list comes from Android itself, not Meta's
  store service, and pins and settings live in Betta's own storage. No
  Meta account, server or feature flag is involved.
- **Modular.** Each part (Library, dock, Quick Settings, each setting) is
  its own module and can be left out of a build.
- **Not yet in SystemUX's place by default.** The released APK runs as an
  ordinary app beside Meta's SystemUX. A separate system build, which takes
  SystemUX's place, is in the repository for testers (see below).

## Screenshots

![Betta's Library in VR, with an app's menu open: Open, Pin to dock, Rename, Hide, App info, Uninstall](docs/screenshots/library-context-menu.webp)

Betta's Library inside VrShell on a Quest 1, with an app's menu open
(Open, Pin to dock, Rename, Hide, App info, Uninstall) and Betta's dock
below it. Screenshot by Anonymous950, taken on their own headset, who
releases it under CC0 as far as they can (the background environment and
app icons belong to their owners).

## What's in it

Two builds come from the same code:

| Build | Package | What it is |
| --- | --- | --- |
| **Betta** (the release APK) | `io.github.bubbagum88.betta` | An app: Betta's screen in a 2D window, as a VrShell panel, and in Betta Home. |
| **Betta System** (testers only, not released) | `com.oculus.systemux` | Takes Meta's SystemUX's place through the Magisk module. Each of SystemUX's panels shows Betta's screen for it. |

What Betta's screen holds (none of it checked on a headset in 0.37):

- **Library**: every app that can be launched, including VR apps with no
  normal launcher entry, marked VR or 2D. Search (Enter opens the first
  result), filter, sort, Betta's own "new" mark, and a long-press app menu.
- **Dock**: pins in your order, recents after them, and Customize (layout,
  tile size, names and badges).
- **Quick Settings**: clock, battery, volume, Wi-Fi and Bluetooth status,
  microphone off, do not disturb and hand tracking.
- **Notifications**: a list and toasts.
- **Settings**, laid out like Quest Settings, with a home page, search and
  pages. It includes hide/rename and pins, storage, Android's own pages,
  a brightness test, and QuestEnhancer's fixes. The root pages are status
  LED, backlight, controller pairing, wireless adb, Meta's telemetry
  switches and **button remapping** (each controller button can take
  another's job, using Meta's own mapping setting, with Reset).
- **Betta's own navigation**: Betta opens its own screens and links
  (`systemux://settings/...` and the like) instead of handing each one to
  Meta's shell.
- **Betta as a VrShell panel service**, the form Meta's own system screens
  take. Betta's screen was first seen inside VrShell this way in 0.25. The
  panel bring-up now copies what stock SystemUX sends, based on a capture
  by Anonymous950, to fix blank panels; that fix is untested.
- **Betta Home** (experimental): an open-source VR home written from the
  OpenXR spec. It has a room, laser and hand pointing, a keyboard panel,
  and Betta's screen on a panel. Apps opened from it get panels of their
  own, which needs root.
- **Betta System only**: Profile (account-free) and Files (your captures)
  panels.

## Requirements

- An **Oculus Quest 1 on firmware v50**, with developer mode on and adb or
  SideQuest. Other headsets and firmware are untested.
- **Root is optional.** The app itself installs without it. Root (Magisk)
  is needed for Settings' root pages, for opening apps inside Betta Home,
  and for the system build.
- [QuestEnhancer](https://github.com/Bubbagum88/QuestEnhancer) is optional.
  The LED and backlight pages drive its tools when they're installed.

## Install

1. Download the APK from the latest
   [release](https://github.com/Bubbagum88/betta-quest/releases), for
   example `betta-r162-10851cc.apk`.
2. Install it from a PC:
   ```
   adb install -r betta-r162-10851cc.apk
   ```
   (On Windows in PowerShell, from the platform-tools folder: `.\adb ...`.)
   SideQuest works too.
3. Open **Betta** from Library > Unknown sources.

Every build since 0.12 is signed with the same key, so a newer build
installs over an older one and keeps your pins. Coming from 0.11 or the old
**Quest Shell** app (`io.github.bubbagum88.questshell`)? Uninstall it once
first: it was signed differently and won't update into Betta.

This repository's CI signs with a private key kept in its GitHub secrets,
so only its own builds install over Betta. An APK you build yourself is
signed with the committed debug key (`app/betta-debug.keystore`) and won't
install over a CI build: uninstall Betta first (you lose your pins).

### Optional permissions (over adb)

```
adb shell appops set io.github.bubbagum88.betta GET_USAGE_STATS allow
adb shell appops set io.github.bubbagum88.betta WRITE_SETTINGS allow
```

The first gives recent-first sorting, sizes in Storage and dock recents
from apps opened outside Betta. The second is only for the brightness test.
Root pages ask Magisk for root the first time; pick "Forever".

### Opening Betta's other forms

- **Window**: open Betta from the Library.
- **VrShell panel** (put the headset on first):
  ```
  adb shell am broadcast -a com.oculus.vrshell.intent.action.LAUNCH -n com.oculus.vrshell/.ShellControlBroadcastReceiver -d io.github.bubbagum88.betta/io.github.bubbagum88.questshell.PanelService
  ```
- **Betta Home**: open "Betta Home" from Library > Unknown sources.

### This branch: LineageOS

The `lineage` branch is the build for [LineageOS on the Quest 1](docs/LINEAGE-PORT.md)
(Android 10, Lineage 17.1). It has no VrShell panel services, no `systemux`
build and no Magisk module, because Lineage has no VrShell or SystemUX to plug
into. Betta takes their place on top of the Android and OpenXR stack:

- **Betta Home** is Android's HOME app. It is an OpenXR client (the Khronos
  loader, `KHR_android_create_instance` and `KHR_opengl_es_enable` only), so it
  does not depend on Meta's runtime. On this build the runtime is
  [Monado](https://gitlab.freedesktop.org/monado/monado), with a Quest 1
  driver in [monado-quest1](https://github.com/Bubbagum88/monado-quest1).
  Poses reach Betta through a small shared-memory file, so tracking can be
  swapped without changing Betta.
- **What Home does:** a room (Betta's own dome, or a plain grid), panels sized
  by pixels per degree that you can move, resize and close with a control bar,
  other Android apps as windows on panels (Betta's own launches so far), laser
  and gaze pointing, controller outlines drawn in front of the panels, eye
  height and recenter, a keyboard panel, and a controller test panel that maps
  raw buttons and shows Monado's frame timing.
- **Layouts and themes:** selectable layouts and separate themes, plus a
  universal bar. Settings follows the same structure, with Android-backed pages
  and root pages (fan, LED, backlight, pairing, root access) through the
  image's root helper, which only Betta's own signing key may call.
- **Status:** all of this is built by CI. Only the parts named in the PRs were
  seen on a headset, and the Lineage image itself is still in bring-up
  (controller input into Home is the main open item). Check the pull
  requests and [docs/SPEC-PARITY.md](docs/SPEC-PARITY.md) for what is
  done, partial and open against the behaviour specs.

Plans and maps: [docs/LINEAGE-PORT.md](docs/LINEAGE-PORT.md),
[docs/LINEAGE-MAP.md](docs/LINEAGE-MAP.md),
[docs/LINEAGE-IMAGE.md](docs/LINEAGE-IMAGE.md),
[docs/SETTINGS-LINEAGE.md](docs/SETTINGS-LINEAGE.md),
[docs/PANEL-API.md](docs/PANEL-API.md) and
[docs/OVERLAY-FEATURES.md](docs/OVERLAY-FEATURES.md).

## Removing it

Uninstall it like any app. Its only data is its pins and preferences,
which Android deletes with it. Button remapping, the adb port and Meta's
telemetry switches are system settings, so they stay as you set them: use
**Reset** under Button remapping first if you changed it. The LED and
backlight settings belong to QuestEnhancer's modules. If you installed the
Magisk module, remove it in Magisk and reboot; it removes what it added.

## Building from CI

Every push to `main` builds in
[Actions](https://github.com/Bubbagum88/betta-quest/actions?query=branch%3Amain).
The `betta-r<run>-<commit>` artifact holds the Betta APK, the Betta System
APK, the xr-probe APK and the Magisk module zip.

## How it's built

| Module | What it holds |
| --- | --- |
| `core` | The app catalog (with last-used times, `Usage`), pin storage (rules in `PinOrder`, with unit tests), the shared app tile and long-press menu, and the `ShellFeature` / `ShellHost` interfaces. |
| `feature-dock` | The dock: pins and recents. Layouts are swappable: each implements `DockLayout` and is listed in `DockLayouts.ALL`; style in `DockStyle` (unit tests). |
| `feature-quicksettings` | Clock, battery, volume, Wi-Fi and Bluetooth status, mic, do not disturb and hand tracking (words in `StatusText`, with unit tests). |
| `feature-settings` | Settings laid out as Quest Settings (`SettingsPages`), one class per section (`SettingsSection`), QuestEnhancer's fixes (`TweakCatalog`), button remapping (`ButtonMapping`), with unit tests. `RootSection` runs root tools off the main thread; `core` has `Root` (`su -c`). |
| `feature-library` | The app grid with search, filter and sort (`LibraryQuery`) and the "new" mark (`LibrarySeen`), with unit tests. |
| `feature-notifications` | The notification list and toasts (`NotificationHub`, `ToastQueue`). |
| `feature-profile` | The account-free Profile panel (system build). |
| `feature-files` | The captures panel (system build). |
| `xr-home` | Betta Home: the OpenXR room, pointers and panels (native code). |
| `xr-probe` | A developer tool: what Meta's OpenXR runtime offers a non-Meta app. |
| `magisk` | The Magisk module, its rollbacks and its PC tests. |
| `app` | The window, the VrShell panel service, Betta Home's activity and the two builds (`betta`, `systemux`). The window's features are listed in `Features.java`, each panel's in `PanelFeatures.java`. |

Rules:

- A feature uses only `core`, never another feature, so any feature can be
  left out of a build without breaking the rest.
- To add a feature: a new `feature-NAME` module implementing `ShellFeature`,
  then one line each in `settings.gradle`, `app/build.gradle` and
  `Features.java`.
- Anything specific to Meta's firmware goes only in `core`, behind a clearly
  marked adapter, so the rest works on any Android.

### Build it yourself

Needs JDK 17 and the Android SDK (platform 34), with `ANDROID_HOME` set or
`sdk.dir=...` in a `local.properties` file. The Gradle wrapper fetches
Gradle 8.9 itself:

```
git clone https://github.com/Bubbagum88/betta-quest
cd betta-quest
./gradlew testDebugUnitTest :app:assembleDebug     (gradlew.bat on Windows)
```

The APKs are `app/build/outputs/apk/betta/debug/app-betta-debug.apk` (Betta) and
`app/build/outputs/apk/systemux/debug/app-systemux-debug.apk` (Betta System). CI runs the same
build on every push (`.github/workflows/build.yml`).

## Testing it

Reports from a headset are the most useful thing right now. Useful checks:
does Betta's window open and do its screens work, does the VrShell panel show
Betta's screen or a blank frame, does Betta Home start, and do pins survive
a restart. A log helps a lot:

```
adb logcat -d > betta-log.txt
```

Send what you saw, and the log, to the maintainer, Bubbagum88, or open an
issue.

## Licence

GPL-3.0, see [LICENSE](LICENSE).
Copyright (C) 2026 the Betta contributors; the git history shows who wrote
what. The Gradle wrapper (`gradlew`, `gradlew.bat`, `gradle/wrapper/`) is
Gradle's, under the Apache License 2.0 as its own headers say.

Betta is not affiliated with or endorsed by Meta. "Meta", "Oculus" and
"Quest" are Meta's trademarks, used here only to say what Betta runs on.
It contains no Meta code or binaries: features are written from behaviour
specs (clean room), not from Meta's code.

## Credits

- [QuestEnhancer](https://github.com/Bubbagum88/QuestEnhancer), made by
  Anonymous950 (GitHub [Anonymous941](https://github.com/Anonymous941/QuestEnhancer)),
  GPL-3.0. Betta began as a
  branch of Bubbagum88's QuestEnhancer fork, so this repository's history
  includes QuestEnhancer's commits up to the split, Anonymous950's among
  them. None of QuestEnhancer's code is in Betta's files today; Betta's root
  settings drive QuestEnhancer's tools (`questled`, `qebacklight`) when
  they are installed.
- Anonymous950 also captured what stock SystemUX sends on VrShell's panel
  socket; Betta's panel bring-up copies that behaviour (no Meta code).
- [Lightning Launcher](https://github.com/threethan/LightningLauncher) by
  Ethan Medeiros (threethan), GPL-3.0: the design of hiding and renaming
  apps, Enter in search opening the first result, and opening Meta's
  `systemux://` pages through VrShell (`MetaShell`). Its launcher-app
  features (window sizes, time used) have been removed from Betta.
- Betta Home uses the [Khronos OpenXR loader](https://github.com/KhronosGroup/OpenXR-SDK)
  (Apache-2.0).
- [Monado](https://gitlab.freedesktop.org/monado/monado), the open-source
  OpenXR runtime (Boost Software License 1.0), which Betta Home runs on in the
  Lineage build, and the Monado contributors. The Quest 1 driver and compositor
  work is in [monado-quest1](https://github.com/Bubbagum88/monado-quest1).
- The LineageOS device tree for the Quest 1 (monterey) is by literallycat
  and the LineageOS contributors; the Lineage image work is in
  [lineage_device_oculus_monterey](https://github.com/Bubbagum88/lineage_device_oculus_monterey).
- The behaviour specs Betta is written from are the clean-room research in
  [quest1-DECOMP](https://github.com/Bubbagum88/quest1-DECOMP). Betta's code
  cites the specs, not Meta's code.
