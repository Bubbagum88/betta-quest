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

## Pause panel

Source: SystemUX `panelapp/destinationui/pause` (view 931 lines, view model
532) and the `pause_view` / `contexual_buttons` layouts. Rewritten in
`feature-destination` (`destination_view.xml`, `PauseButtons`).

| Stock class | Status | Betta |
| --- | --- | --- |
| `pause_view` layout | read, rewritten | Left half, 32 margins, from the bottom: two 172-wide 40-tall pill buttons 12 apart (Resume = primary accent, Quit = secondary), 24 above them the contextual row, 24 above that the title (36 sp bold) and its 2-line limit. Right half = stock's roster column, left empty (account-bound) |
| `PauseDestinationView` resume / quit | read, already matched | Stock sends `systemux pauseStateResult resume/quit` then closes; v50 VrShell refuses that word from Betta (spec 46 sec 5.4), so Betta closes the panel to resume and force-stops the app as root to quit (unchanged) |
| `PauseDestinationViewModel` title | read, rewritten | The paused app's label; Betta's own wording when unknown |
| `ContextualButtonsView` (pause: screenshot, record, cast, report) | read, changed | Betta's captures live in its sharing panel, so the row holds stock's 82x68 rectangular Sharing button (corner 16, card on media 344854, 24 glyph + label 4 apart) that opens it. Report is Meta-only |
| Trial time left, background art, roster, invite, party travel dialogs | dropped | Store and account-bound |
| `prelaunch` view (`PrelaunchDestinationView`, view model) | read, rewritten | Same column; a 40 back button 32 from top and start opens the Library; no contextual row; one "Open" button in the secondary slot that sends `systemux resumeDeferredLaunch` then closes the panel (stock sends both; Betta sent only the first). Betta's old Cancel button is gone (stock has none for a ready app) |
| Prelaunch install / purchase / join / invite states, download progress, facepile | dropped | Store and account-bound |

## Profile panel — later

`panelapp/profile`: 36 files, 8,292 lines. Mostly account/social (follow,
upsell); the local parts (multi-user switch, name) are in scope.

## Over-game overlay — later

VrShell `ShellOverlayApp` and its flows (spec 42). Betta has
`core/OverlayFlow`, `core/OverlayFlowController` and Home's overlay session;
wiring is shared with the "Add sharing, small panels, Guardian and overlay"
work.

## Power / pause dialogs — later

No SystemUX Java class for a power menu was found by name; to be located in
VrShell or `com.oculus.systemactivities` before porting.
