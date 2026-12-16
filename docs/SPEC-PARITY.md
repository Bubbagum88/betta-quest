# Betta against the quest1-DECOMP specs: what exists, what is partial, what is missing

Written 2026-12-15, updated the same evening with the merged PRs up to 105. Written from the specs index
([research/shell/specs/README.md](https://github.com/Bubbagum88/quest1-DECOMP/blob/main/research/shell/specs/README.md))
and this repository's feature code. **Not tested:** each status is judged from the module's
class names and header comments, not by running it; nothing here was seen on a headset unless
another doc says so. Behaviour only; no Meta code is used.

Status: **have** (a module implements it), **partial**, **missing**, **n/a on Lineage**
(the spec describes VrShell/SystemUX internals that Betta Home replaces), **no spec**
(Betta behaviour with nothing in the specs behind it).

| Spec | Function | Betta | Status |
| --- | --- | --- | --- |
| 01, 15 | Library: sort, filter, search, details, "new" mark, app menu | `feature-library` | have (details page not confirmed) |
| 02, 12 | Dock: pins, recents, bar behaviour | `feature-dock`, `core/Pins`; universal bar geometry (PR 105, spec 51) | have |
| 07 | Dock layouts, tile size, names, badges | `DockLayouts`, `DockStyle` | have |
| 03, 14 | Quick settings: clock, battery, volume, Wi-Fi, Bluetooth, Meta toggles (mic, DND, hand tracking) | `feature-quicksettings` | partial: Wi-Fi, Bluetooth and wireless debugging switches (PR 95); Meta toggles need root and Meta's store, hand tracking has no Lineage backend |
| 13 | Notifications panel and toasts | `feature-notifications` | have |
| 16 | Profile (local stand-in) | `feature-profile` | have (account-free); picture planned |
| 05, 06, 08 | Settings structure, Android pages, root pages (LED, backlight, pairing, adb) | `feature-settings` | have |
| 09, 10 | Telemetry page and switches | `TelemetrySection` | have; drop on Lineage (no Meta telemetry) |
| 24-28 | The 274-item settings catalogue (display, accessibility, Guardian, tracking, sound, DND, power, language, about, developer, Bluetooth, mouse, capture, keyboard, security, permissions, home, breaks) | about 14 sections | partial: far from 274; not counted item by item |
| 21 | Controller settings: thumbstick calibration, button remapping | `ButtonMapping`, `ButtonMappingSection` | partial: remapping has code, no calibration, and no Lineage input path reads the mapping yet |
| 18 | System dialogs | `feature-dialogs` | have (stock path; Lineage dialogs are plain Android) |
| 19 | Pause screen / destination UI | `feature-destination` | partial (147 lines; not compared to the spec) |
| 20 | Control bar under each window (close, resize, move) | Home control bar, PR 89; dragged-window follow, PR 100 | partial: merged, not headset-seen |
| 22 | Sharing and file viewer | `feature-sharing`, `feature-files` | partial: photo/video and files have; casting missing |
| 23 | Small panels: app menu, virtual objects (mirror, portal), captions | `feature-contextmenu` | partial: app menu only; mirror, portal and captions missing |
| 30, 38 | Keyboard | Home's own `Keyboard` | have (in Home) |
| 37, 39 | Panel rendering and pointer hit-testing | Home quad layers, ray + gaze; lasers and controllers drawn after panels (PR 103) | partial: not seen with controllers |
| 43, 29 | 2D app windows on panels, launch routing | Home `openAppWindow`, panel host service (PR 94), proposal PR 92 | partial: the framework hook in the Lineage frameworks is not built, so other apps still land on display 0 |
| 47 | Panel geometry: cylinder in pixels, resizing, desktop and monitors, save/restore windows, 13 layer slots | Home quads sized by pixels per degree (PR 84), move/resize (PR 89) | partial: no cylinder, no saved windows, sharpness not headset-checked |
| 41, 48 | Environment loading and the scene file format | Betta's own dome and home-choosing rules (PR 87); environments thread owns the rest | partial: dome only, no glTF scene loader; home list rules (PR 86) not merged |
| 50 | Home store and home manager | Quest1HomeManager is a separate repo | missing in Betta |
| 45, 26 | Guardian setup and boundary | `core` Guardian state model (PR 85) | partial: model only, no boundary from Monado |
| 42 | Over-game overlay app | `core` overlay flow controller (PR 85); features and blockers in PR 104 | partial: model only, needs Monado overlay |
| 32-36 | ShellEnv, runtime, system button, hand-off to VR apps | Home as HOME app (HomeSlot) | partial: HOME works; system button and VR app hand-off open |
| 11, 17, 31, 34, 40, 44, 46, 49 | VrShell panel services, socket, services, commands, native panels | `PanelInput` in core | n/a on Lineage: the VrShell panel client was removed (old launcher cleanup) |

## Betta behaviour with no spec behind it

- Hide and rename apps (`AppCustom`): design credited to Lightning Launcher; the coordinator
  decision is to keep it as a Betta library feature in the system's own style.
- Enter in search opens the first result: kept as a small search convenience.
- `MetaShell` (opens Meta's pages through VrShell): stock plumbing, kept.
- Head-gaze pointer, controller test panel, recenter (this month's Home work): Betta's own,
  needed because Monado had no controller profile yet.

## Who owns what now (2026-12-15)

Panel geometry and control bar: panel-sizing thread. Environments and home rules: environments thread. Settings catalogue and root pages: settings thread. Sharing, small panels, Guardian, overlay: that thread. Layouts and themes: layouts thread. Controllers and input (21, 39): this thread. Display-0 launch hook (framework side) and saving/restoring windows: panels thread. System button: overlay thread. Thumbstick calibration: controllers thread. VR-app hand-off (Home yields to a launched VR app and comes back; multi-client focus and visibility with Monado, specs 32-36): this thread, with the overlay thread. Casting: parked.

## Proposed rework order

1. **Panels as the system's surface (47, 20, 43):** a pixels-per-degree panel model (fixes text),
   panel resize and move, then the control bar; other apps' launches through the framework hook.
2. **Input (21, 39):** controller pointer from OpenXR actions once Monado reports a profile,
   Lineage button-mapping reader, thumbstick calibration.
3. **Home (41, 48, 32-36):** environment loader and chooser, system button, VR app hand-off.
4. **Settings catalogue (24-28):** raise coverage from the keep list in spec 24, Lineage-relevant
   pages first (display, sound, Bluetooth, tracking, Guardian once it exists).
5. **Sharing, small panels, Guardian, overlay (22, 23, 45, 42)** after the compositor can support them.

The visual side (layouts and themes) belongs to the layouts and themes thread.
