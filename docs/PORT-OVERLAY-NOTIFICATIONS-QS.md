# Port checklist: overlay, notifications, toasts, quick settings, pause, profile

Rewrite of Meta's over-game UI and the small system panels into Betta's own
code on `lineage`. Source read: quest1-DECOMP `meta-apps/com.oculus.systemux`
(SystemUX 455910822, firmware v50 `user-49845030443200410`), its jadx Java and
`resources/res` layouts, plus VrShell 455911078 `libshell.so` for the overlay
(spec 42). Behaviour and numbers are copied; no Meta code, names in our
classes, strings, icons or art. Specs: 03, 13, 14, 16, 18, 19, 42, 49, 53, 59.

Status words: **read** = every line of the class read; **rewritten** = its
behaviour is in Betta (file named); **dropped** = left out on purpose (why);
**later** = not read yet. Nothing here has been seen on a headset unless a
row says so; "CI" means it builds and its unit tests pass.

## Quick settings (`panelapp/quicksettings`, 22 files, 7,847 lines)

Betta: `feature-quicksettings/QuickSettingsFeature`, `QsRules` (tested in
`QsRulesTest`), `QsWidgets`; state from `service-quicksettings` (PR 191) and
the root helper. Panel 800 x 500 in Home (`HomeScreens`).

| Stock class | Lines | Status | Where / why |
| --- | --- | --- | --- |
| `quick_settings_view.xml` (layout) | 365 | read, rewritten | `QuickSettingsFeature.createView`: 24 side/bottom padding; header 26 down, 40 tall (headset battery 24 icon + 4 gap; controllers 20 icon, 16 before; date centred; Settings right); large sliders 26 below, 40 tall, 16 apart; tiles 132 tall, 16 apart; toggles 112 x 40, 16 gaps, packed flow (six a row in 752) |
| `QuickSettingsPanelApp` | 407 | read, rewritten | 800 x 500 layer (its `tabletWidth`/`tabletHeight`); Guardian client callbacks feed the Guardian tile (Betta: Monado playspace via helper `get playspace`). Overlay-mode flag hides the passthrough setting: no passthrough tile on Lineage yet |
| `QuickSettingsPanelService` | 34 | read | Panel service entry only; Betta's Home opens the panel by route `systemux://quick_settings` |
| `QuickSettingsView` | 1,539 | read, rewritten | Wiring of each control (below), date tap to date-and-time, Settings button, tooltips (Betta: content descriptions), startup latency log (dropped: telemetry) |
| `QuickSettingsViewModel` | 1,765 | read, rewritten | Volume 0-255 (write rounds, read truncates: `QsRules.volumeIndex/volumeSlider`); brightness 0-99 (`QsRules.brightness*`, Lineage writes Android `screen_brightness` through the helper: headset check); mic, DND (clears `immersive_do_not_disturb` on off), hands in Meta's settings keys (backend); battery colours at 10 / 20 % (`QsRules.batteryLevel`); controller rows hidden when not connected or hands on; date pattern "EEE, MMM d, yyyy" best for the locale; Guardian label by bound type 2/4/5 (`QsRules.guardianLabel`); night-shift 250 ms gate (`QsRules.NightShiftGate`). Telemetry events dropped |
| `util/QuickSettingsButtonUtil` | 1,288 | read, rewritten | Each button's click: mic flip, reset view (`actionReorient` = `host.resetView()`), DND flip, hands flip, night shift (accepted tap acts after 250 ms), Wi-Fi tile -> Wi-Fi settings, Guardian tile -> tracking-off dialog in 3DoF else guardian-adjust dialog (`QsRules.guardianRoute`). Face/eye toggles with their toasts, assistant, bug report, Link/Air Link, captions, fitness overlay, display-mode switch, passthrough tuner: dropped (below) |
| `util/ControllerStateModule` | 172 | read | Controller connection, battery, 3DoF state. Betta: no controller feed on Lineage yet, so controller rows stay hidden as stock does for a disconnected controller |
| `util/HeadsetBatteryTooltipHelper` | 60 | read, rewritten | Headset battery from Android's battery broadcast |
| `util/FitnessTrackerSettingUtil` | 60 | dropped | Fitness overlay (account feature) |
| `QuickSettingsPrivacySidesheet{App,Permission,View}` | 179 | read, later | Per-app "using mic/camera now" side sheet; needs a permission-usage feed Betta doesn't have yet |
| `databinding/*`, `BR`, `R`, `DataBinderMapperImpl` | 2,343 | read | Generated glue. `QuickSettingsViewBindingImpl.executeBindings` was not decompiled by jadx, so the Wi-Fi tile's subtitle text is ours (`QsRules.wifiSubtitle`) |

Dropped tiles, with why: Link / Air Link (PC + account), assistant (cloud),
bug report (Meta upload), face and eye tracking (no Quest 1 hardware), fitness
overlay (account), live captions (cloud), display-mode switch (no Lineage
multi-window command yet), passthrough tuner (no Lineage passthrough yet).

Betta additions kept from the old panel (not in stock), at the end of the
toggle row: Bluetooth and wireless debugging, through the root helper.

Headset checks (quick settings):

1. Open quick settings: one 800 x 500 panel, header / sliders / tiles /
   toggles in that order; capture.
2. Volume slider moves the media volume; volume keys move the slider.
3. Brightness slider: does Android's `screen_brightness` change the Quest 1
   panel on Lineage? (If not, brightness waits on the stream-8 service.)
4. Mic, DND, hands: each toggles and follows a change made elsewhere
   (`su -c am broadcast` commands in docs/SERVICE-QUICKSETTINGS.md).
5. Night display: two quick taps change it once.
6. Guardian tile reads Off / Stationary / Roomscale from Monado's playspace
   and opens the play-area panel.

## Notifications panel and toasts — later

| Package | Files | Status |
| --- | --- | --- |
| `panelapp/notifications` | 32 (4,925 lines) | later |
| `panelapp/anytimeui/toast` (ToastController, sound, policies, ToastLayerView) | 9 (2,385) | later |
| `panelapp/anytimeui/tablet/notifications` (badge) | 2 (156) | later |
| `notifications` (view, toast config, seen state, data set) | 24 (2,518) | later |
| `vrnotifications` (builder, actions, display decision, duration) | 31 (3,610) | later |
| `vrshell/notifications/INotificationProviderV2` | 1 (220) | later |

## Pause / destination panel — later

`panelapp/destinationui`: 99 files, 18,549 lines. Pause and prelaunch views
are in scope; Horizon Home worlds, travel, rosters, facepiles and GraphQL are
account-bound and will be dropped.

## Profile panel — later

`panelapp/profile`: 36 files, 8,292 lines. Mostly account/social (follow,
upsell); the local parts (multi-user switch, name) are in scope.

## Over-game overlay

Source: VrShell v50 `libshell.so` (Ghidra C in quest1-DECOMP
`meta-apps/com.oculus.vrshell/native/libshell/part002.c`), the overlay flow
controller's functions at 002e8324 (reset), 002e8418 (broadcast routing),
002e8638 (intent routing), 002e876c (frame), 002e89b8 (home button),
002e8b0c (primary package), 002e8c44 (resume request), and the Guardian and
keyboard flows' URI checks (002e7a68, 002e9218). Spec 42 has the overview.
Rewritten in `core/OverlayFlowController` (9 tests). These addresses are not
in the VrShell native port's in-scope list (docs/vrshell-native-port).

| Stock piece | Status | Betta |
| --- | --- | --- |
| Current flow | read, rewritten | One current flow; a new one ends the old one (Betta's first version kept a set) |
| Broadcast / intent routing | read, rewritten | Guardian, launch and similar requests go to Guardian first, then keyboard, then desktop; desktop plays an "appear" cue when it wasn't up. Dialog broadcasts aren't routed here. Notification and other broadcast kinds go to other controllers (not ported here) |
| Home button | read, rewritten | Unless Guardian is current, resets and plays a "dismiss" cue. Stock checks one more frame-state flag that wasn't identified |
| Primary package change | read, rewritten | A different non-system app resets the overlay (immersive vs not are separate reasons) unless the change is silent, then becomes the primary package; every reset forgets it first |
| Reset reasons | read, partly | Numbers 1, 4, 6, 7 seen in the code; their names sit in a string table not in the decompile, so Betta names them by use |
| Frame loop, compositor submit, keyboard draggable mode | not here | xr-home / compositor work (spec 42 sections 1, 4, 6) |
| Assistant flow, analytics | dropped | Meta-only |

## Power dialog — found, not SystemUX

The power-off / restart dialog is not in SystemUX or VrShell. It comes from
`system_server`: `ShutdownThread` asks Meta's `SystemUIRenderService` for a
renderer of type RESTART_SHUTDOWN (answers RESTART, SHUTDOWN, CANCEL) and
falls back to Meta's native-drawn `VrAlertDialog` (Shut down / Restart / No)
when no renderer is registered; on v50 no decompiled app registers one
(quest1-DECOMP `research/meta-os/specs/interfaces/framework-services-jar.md`
and `framework-system-services.md` section 31). On Lineage the long-press
goes to AOSP's own power menu instead. Drawing it in VR is framework /
system-dialog work (stream 6, feature-dialogs), so it is out of this
checklist.

