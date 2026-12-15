# Betta against the quest1-DECOMP specs: what exists, what is partial, what is missing

Written 2026-12-15 from the specs index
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
| 02, 12 | Dock: pins, recents, bar behaviour | `feature-dock`, `core/Pins` | have |
| 07 | Dock layouts, tile size, names, badges | `DockLayouts`, `DockStyle` | have |
| 03, 14 | Quick settings: clock, battery, volume, Wi-Fi, Bluetooth, Meta toggles (mic, DND, hand tracking) | `feature-quicksettings` | partial: Wi-Fi/Bluetooth are status + shortcut; Meta toggles need root and Meta's store, hand tracking has no Lineage backend |
| 13 | Notifications panel and toasts | `feature-notifications` | have |
| 16 | Profile (local stand-in) | `feature-profile` | have (account-free); picture planned |
| 05, 06, 08 | Settings structure, Android pages, root pages (LED, backlight, pairing, adb) | `feature-settings` | have |
| 09, 10 | Telemetry page and switches | `TelemetrySection` | have; drop on Lineage (no Meta telemetry) |
| 24-28 | The 274-item settings catalogue (display, accessibility, Guardian, tracking, sound, DND, power, language, about, developer, Bluetooth, mouse, capture, keyboard, security, permissions, home, breaks) | about 14 sections | partial: far from 274; not counted item by item |
| 21 | Controller settings: thumbstick calibration, button remapping | `ButtonMapping`, `ButtonMappingSection` | partial: remapping has code, no calibration, and no Lineage input path reads the mapping yet |
| 18 | System dialogs | `feature-dialogs` | have (stock path; Lineage dialogs are plain Android) |
| 19 | Pause screen / destination UI | `feature-destination` | partial (147 lines; not compared to the spec) |
| 20 | Control bar under each window (close, resize, move) | none found | missing |
| 22 | Sharing and file viewer | `feature-sharing`, `feature-files` | partial: photo/video and files have; casting missing |
| 23 | Small panels: app menu, virtual objects (mirror, portal), captions | `feature-contextmenu` | partial: app menu only; mirror, portal and captions missing |
| 30, 38 | Keyboard | Home's own `Keyboard` | have (in Home) |
| 37, 39 | Panel rendering and pointer hit-testing | Home quad layers, ray + gaze | partial: works as a plan in code, not seen with controllers |
| 43, 29 | 2D app windows on panels, launch routing | Home `openAppWindow`, root launch | partial: Betta's own launches only; other apps' launches need the framework hook (LINEAGE-MAP 2.1) |
| 47 | Panel geometry: cylinder in pixels, resizing, desktop and monitors, save/restore windows, 13 layer slots | Home flat quads at fixed places | partial: no cylinder or pixels-per-degree model, no resize, no saved windows; also the cause of the soft text |
| 41, 48 | Environment loading and the scene file format | Home draws a grid room | missing: no glTF scene loader, no environment choice |
| 50 | Home store and home manager | Quest1HomeManager is a separate repo | missing in Betta |
| 45, 26 | Guardian setup and boundary | none | missing (Monado has none) |
| 42 | Over-game overlay app | none | missing (needs Monado overlay) |
| 32-36 | ShellEnv, runtime, system button, hand-off to VR apps | Home as HOME app (HomeSlot) | partial: HOME works; system button and VR app hand-off open |
| 11, 17, 31, 34, 40, 44, 46, 49 | VrShell panel services, socket, services, commands, native panels | `PanelLink`, `PanelSocket`, `PanelInput` in core | n/a on Lineage: stock-only, kept for merges |

## Betta behaviour with no spec behind it

- Hide and rename apps (`AppCustom`): design credited to Lightning Launcher; the coordinator
  decision is to keep it as a Betta library feature in the system's own style.
- Enter in search opens the first result: kept as a small search convenience.
- `MetaShell` (opens Meta's pages through VrShell): stock plumbing, kept.
- Head-gaze pointer, controller test panel, recenter (this month's Home work): Betta's own,
  needed because Monado had no controller profile yet.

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
