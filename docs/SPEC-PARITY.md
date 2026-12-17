# Betta against the quest1-DECOMP specs: what exists, what is partial, what is missing

Written 2026-12-15 (merged PRs up to 105); refreshed 2026-12-16 with the merged PRs up to 208
and specs 50 to 59. Written from the specs index
([research/shell/specs/README.md](https://github.com/Bubbagum88/quest1-DECOMP/blob/main/research/shell/specs/README.md)),
this repository's code and the merged PR titles. **Not tested:** each status is judged from
the code and the PRs, not by running it; nothing here was seen on a headset unless another doc
says so. Behaviour only; no Meta code is used. The project-wide view (every Meta component,
not only the shell, with Monado's parts) is quest1-DECOMP's
[REWRITE-PROGRESS.md](https://github.com/Bubbagum88/quest1-DECOMP/blob/main/REWRITE-PROGRESS.md).

Status: **have** (a module implements it), **partial**, **missing**, **n/a on Lineage**
(the spec describes VrShell/SystemUX internals that Betta Home replaces), **no spec**
(Betta behaviour with nothing in the specs behind it).

| Spec | Function | Betta | Status |
| --- | --- | --- | --- |
| 01, 15 | Library: sort, filter, search, details, "new" mark, app menu | `feature-library`; grid in the universal-bar style (PR 115); stock size 800x500 (PR 179); stock sort and filter rules (PR 207); `service-library` serves the list with stock's columns (PR 194) | have (details page not confirmed) |
| 02, 12, 51 | Dock: pins, recents, the universal bar's geometry | `feature-dock`, `core/Pins`, `app/DockBar`; dock as its own bar panel under the Library (PRs 169, 179: 799x68); the universal bar placed in front of the user, with a grab handle (PRs 199, 200) | have |
| 07 | Dock layouts, tile size, names, badges | `DockLayouts`, `DockStyle` | have |
| 03, 14 | Quick settings: clock, battery, volume, Wi-Fi, Bluetooth, mic, do not disturb, hand tracking | `feature-quicksettings`, stock v50 layout and rules (PR 205); Wi-Fi, Bluetooth, wireless debugging (PR 95), mic mute (PR 138); state in `service-quicksettings` under stock's keys (PR 191), do not disturb kept in step with Android's (PR 196) | partial: hand tracking has no Lineage backend |
| 13 | Notifications panel and toasts | `feature-notifications`; access granted through root once (PR 141) | have |
| 16 | Profile (local stand-in) | `feature-profile` | have (account-free); picture planned |
| 05, 06, 08 | Settings structure, Android pages, root pages (LED, backlight, pairing, adb) | `feature-settings`; opens in place inside Home, Android pages in a Home window (PR 109); the stock frame: category grid, side nav, one section at a time (PR 203), stock 72 dp rows and 40 x 24 toggles (PR 204) | have |
| 09, 10 | Telemetry page and switches | `TelemetrySection` | have on stock; dropped on Lineage (no Meta telemetry) |
| 24-28 | The 274-item settings catalogue | about 20 sections: night light, do not disturb, About (PR 116), Manage apps (128), clear caches (130), app notifications and default apps (137), security, accessibility, TTS, keyboard (156), export/import (154), Homes (147) | partial: far from 274; not counted item by item |
| 21 | Controller settings: thumbstick calibration, button remapping | `ButtonMapping`, `ButtonMappingSection` | partial: no calibration; no Lineage input path reads the mapping yet |
| 18 | System dialogs | `feature-dialogs`; v50 arrangement and sizes (PR 172); on their own panel in Home (PR 175) | have |
| 19, 53 | Pause screen / destination UI | `feature-destination`; v50 arrangement and sizes (PR 120), the app's icon (PR 152) | have |
| 20 | Control bar under each window (close, resize, move, minimise, back) | Home control bar (PR 89) in the system's order with back (PR 174); minimise and a tray (PRs 148, 163); corner resize (PRs 184, 187) | have in code; not headset-seen |
| 22, 54 | Sharing, casting and the file viewer | `feature-sharing`, `feature-files`; v50 panel arrangement and Recent grid (PR 176); Lineage photo and video through a root screen grab (PR 180); cast to a browser through Horizon's media service, stock only (PR 145) | partial: no casting on Lineage |
| 23 | Small panels: app menu, virtual objects (mirror, portal), captions | `feature-contextmenu` | partial: app menu only; mirror, portal and captions missing |
| 30, 38 | Keyboard | Home's own `Keyboard`; `service-ime` is the Android input method with stock's rules (PR 193) | have |
| 37, 39 | Panel rendering and pointer hit-testing | Home quad layers, ray + gaze; lasers and controllers drawn after panels (PR 103); a panel redraws only when it changed (PR 119); trigger shown on the controller (PR 123); pointer rays, picking, grip and trigger grabs and drags from VrShell's input layer (PR 199); grip-move windows (PR 200) | partial: controllers not reliably present at boot (a Monado-side issue under study) |
| 29, 43, 55 | 2D app windows on panels, launch routing, the display resolver | Home windows: one per app, opened in VR (PR 166), at the app's asked size and resize limits (PRs 107, 111), making room for each other (PR 173); shell launch receiver (PR 122); stock display-resolver answer (PR 113, spec 55); framework patch draft (PR 110, `docs/framework/`) | partial: the Lineage framework hook is not built, so other apps' own launches still land on display 0 |
| 47 | Panel geometry: cylinder, resizing, desktop and monitors, saved windows, layer slots | quads sized by pixels per degree (PR 84); stock panel sizes and per-edge 20 px corners (PRs 169, 179); windows keep their place (PR 107); VrShell's window geometry: pixel model, hit-test, resize, side-by-side (PR 201) | partial: no cylinder, no saved sessions |
| 41, 48 | Environment loading and the scene file format | the chosen home's scene drawn (PR 155); Betta's dome as the fallback | have in code; not headset-seen |
| 50 | Home store and home manager | Homes chooser in Settings, safe uninstall (PR 147); Quest1HomeManager stays separate for stock | have |
| 45, 26 | Guardian setup and boundary | `core` PlayArea from a floor trace (PR 177); floor and boundary sent to Monado (PR 185); setup flow: floor, draw, confirm (PR 188); boundary drawn in Home (PR 189) | have in code; needs a Monado drop with the playspace (monado-quest1 PR 7), not headset-seen |
| 52, 56 | Guardian's SDK IPC and the runtime IPC envelope | none | n/a on Lineage (Monado replaces the runtime); reference for stock |
| 42 | Over-game overlay app | `core` overlay flow controller (PR 85); Home runs as an overlay session over the running app (PR 117) | partial: needs Monado's overlay extension end to end |
| 32-36 | ShellEnv, runtime, system button, hand-off to VR apps | Home as HOME app (HomeSlot); hand-off states logged (PR 118); system-button request routed (PR 157, spec 35); Home pauses windows while not in front (PR 125) | partial: VR-app hand-off with Monado's multi-client focus not headset-checked |
| 57 | App lock | Lock/Unlock in the app menu, launch gated by the device lock (PR 126); state in `service-applock` under stock's keys (PR 195) | have |
| 58, 59 | The shell's look in numbers | stock v50 values in `docs/STYLE-VALUES.md` (PR 170); Betta Classic is the stock look (PR 160); Betta Dark from the newer v50 dark set (PRs 183, 197) | partial: the maintainer judged the 2026-12-16 r645 Home "nothing like Meta"; work continues |
| 11, 17, 31, 34, 40, 44, 46, 49 | VrShell panel services, socket, services, commands, native panels | `PanelInput` in core | n/a on Lineage: the VrShell panel client was removed (PR 202) |

## Meta's system services and Betta's `service-*` modules

Headless modules on `lineage` (stream 5), each using only `core`; UI modules use their
contracts in `core.services`. Headset checks pending for all; commands in each doc.

| Stock component | Betta module | Spec / source | Doc |
| --- | --- | --- | --- |
| VR alert service (overheat, fan, controller heat) | `service-alerts` (PR 181) | stock app, see doc | [SERVICE-ALERTS.md](SERVICE-ALERTS.md) |
| Preferences service (`oculuspreferences`, settings store daemon) | `service-settingsstore` (PR 182) | stock library, see doc | [SERVICE-SETTINGSSTORE.md](SERVICE-SETTINGSSTORE.md) |
| Quick-settings state | `service-quicksettings` (PRs 191, 196) | spec 14 | [SERVICE-QUICKSETTINGS.md](SERVICE-QUICKSETTINGS.md) |
| System keyboard's input method | `service-ime` (PR 193) | spec 30 | [SERVICE-IME.md](SERVICE-IME.md) |
| Library provider | `service-library` (PR 194) | specs 15, 52 | [SERVICE-LIBRARY.md](SERVICE-LIBRARY.md) |
| App lock state | `service-applock` (PR 195) | spec 57 | [SERVICE-APPLOCK.md](SERVICE-APPLOCK.md) |

## Betta behaviour with no spec behind it

- Hide and rename apps (`AppCustom`): design credited to Lightning Launcher; the coordinator
  decision is to keep it as a Betta library feature in the system's own style.
- Enter in search opens the first result: kept as a small search convenience.
- `MetaShell` (opens Meta's pages through VrShell): stock plumbing, kept.
- Head-gaze pointer, controller test panel, recenter (this month's Home work): Betta's own,
  needed because Monado had no controller profile yet.

## Who owns what now (2026-12-16)

The rewrite runs as parallel workstreams: shell (SystemUX panels), VrShell's native side
(Home, windows, input), Settings, overlay/notifications/quick settings, Guardian and homes,
the framework and system-services map, the runtime map (Monado side), and documentation.
Who has claimed each Meta component is in the **Claimed by** column of
[REWRITE-PROGRESS.md](https://github.com/Bubbagum88/quest1-DECOMP/blob/main/REWRITE-PROGRESS.md);
outside contributors claim a row as its
[CONTRIBUTING.md](https://github.com/Bubbagum88/quest1-DECOMP/blob/main/CONTRIBUTING.md) says.
