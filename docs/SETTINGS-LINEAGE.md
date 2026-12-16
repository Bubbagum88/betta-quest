# Settings on LineageOS: what each stock item becomes

Source: quest1-DECOMP specs 24 to 28 (the 274 items and 60 sections of the
stock Settings panel, firmware v50, read from code, nothing tried on a
headset). Stock keeps most values in Meta's own stores
(`SettingsManager`, `PreferencesManager`, guardian config values); none of
those exist on Lineage, so each kept item needs a new home. This page says
which.

Where a value lives on Lineage:

- **Android**: a `Settings.System/Global/Secure` key or an Android service.
  Betta reads and writes it through the root helper's `setting`, `wifi`,
  `bluetooth` and `theme` commands. The helper checks every key and value
  against core's `AndroidSettings` list first; free text never reaches a shell.
- **Helper**: hardware the helper drives directly (backlight, LED, fan,
  pairing, root access).
- **Betta**: a preference Betta keeps itself (and, for input and rendering,
  hands to Betta Home or the runtime).
- **Runtime**: needs Monado or Betta Home to read it; nothing to build in
  Settings until that exists.
- **n/a**: needs Meta's account, cloud or app, or hardware the Quest 1
  lacks. Same drop list as spec 24.

Status: **done** = in `lineage` (not yet tried on a headset, see Verified in
the PR), **next** = Android or helper work that is ready to write, **blocked**
= waits on another piece, **n/a** = not coming.

| Section (items) | Lineage | Status |
| --- | --- | --- |
| AIRLINK (1) | n/a: PC Link needs Meta's PC app | n/a |
| ALL_PERMISSIONS (3) | Android: grant/revoke nine runtime permissions per app (helper `perm`, **done** in Manage apps); overlay position and move-notification are Betta | partly done |
| APP_LOCKS (1) | Betta: locked-app list, checked by Betta's launcher; PIN from the lock screen section | next |
| ASSISTANT_VOICE_STORAGE (3) | n/a | n/a |
| BACKUP (3) | n/a (page stays; says so) | n/a |
| BLUETOOTH (3) | Android: on/off via helper `bluetooth` (**done**); pairing page opens Android's Bluetooth settings (existing Android settings section) | done / next |
| BLUETOOTH_MOUSE (6) | Betta Home: pointer speed, scroll, cursor size, primary button are Betta preferences read by Home's pointer code | blocked on Home |
| BODY_TRACKING_EYE (5), BODY_TRACKING_FACE (2) | n/a: Quest Pro | n/a |
| CAPTURE (9) | Betta: the keys capture reads (resolution, fps, bitrate, eye, stabilisation); auto-sync is n/a. Capture itself is open (LINEAGE-MAP) | blocked on capture |
| CLOSED_CAPTIONS (6) | n/a: needs Meta's caption service | n/a |
| COLOR_CORRECTION (2) | Android: `accessibility_display_daltonizer(_enabled)` (**done**) | done |
| CONNECTED_SERVICES (1) | n/a | n/a |
| CONTROLLER (9) | Betta/Runtime: remap, swap hands, haptics strength, calibration are read by the controller input path (Monado); pairing exists (Controllers page) | blocked on controller input |
| DEVICE_ACCOUNTS (4) | n/a | n/a |
| DEVICE_SECURITY (9) | Android: lock-screen credential via Android's own lock settings activity (**done**: "Screen lock and security" opens it); Betta shows state | partly done |
| DEVICE_STORAGE (1) | Betta: Storage section, plus "Clear all app caches" via helper `storage trim` (`pm trim-caches`) | done |
| DISPLAY (8) | Helper: backlight (existing). Night shift: Android `night_display_*` (**done**). 120 Hz and fit adjustment: n/a on Quest 1 | partly done |
| DISPLAY_THEME (2) | Android: helper `theme` = `cmd uimode night` (**done**) | done |
| DO_NOT_DISTURB (3) | Android: `zen_mode` (**done**); the immersive twin is Betta's own flag | partly done |
| EXPERIMENTAL_FEATURES (11) | Betta: background audio and backlight roll-off as Betta flags; assistant, rewind and avalanche items are n/a | next |
| GUARDIAN_GENERAL (8) | Runtime: boundary colour, double-tap passthrough, redraw. Monado has no Guardian yet | blocked on Guardian |
| GUARDIAN_MIXED_REALITY (5) | n/a: Quest 3 | n/a |
| GUARDIAN_ROOMSCALE (12) | Runtime: sensitivity and intrusion values (spec 26's config numbers become Betta preferences the Guardian reads) | blocked on Guardian |
| HANDS (9) | Runtime: hand tracking is not on Lineage yet | blocked on tracking |
| HEADSET_TRACKING (2) | Runtime: tracking on/off, line-frequency | blocked on tracking |
| HEARING (4) | Android: `master_mono`, `master_balance` (**done**); captions n/a | done |
| INSTALLED_APPS (1) | Betta: Manage apps (version, size, open, force stop, clear data, uninstall; **done**) beside Hide and rename | done |
| KEYBOARD (6) | Betta: autocorrect flag for Home's keyboard (next); Android's keyboard list ("Keyboards" page, **done**); federated learning n/a | partly done |
| LANGUAGE_AND_REGION (7) | Android: 24-hour clock, automatic time and zone (**done**); language (**done**: helper `locale TAG` calls the activity manager's persistent configuration, as Android's Settings does, from a 16-language list); time zone (**done**: helper `timezone ID`, `cmd alarm set-timezone`, 28 zones); temperature unit is Betta | partly done |
| LIBRARY_FILTER_PERSONALIZATION (5) | Betta: Library sort and filter defaults | next |
| MOBILITY (7) | Runtime: height boost, lying down. Haptics and swap hand: Controller row. Voice controller n/a | blocked |
| PERMISSIONS_PER_GROUP (2) | n/a | n/a |
| PHONE_NOTIFS (2) | n/a (phone notifications). Per-app notification and default-app choices: Android's own pages from Android settings (**done**) | n/a |
| PRIVACY_AUDIENCE (5), PRIVACY_SOCIAL (3) | n/a | n/a |
| PRIVACY_DATA_AND_ANALYTICS (4) | n/a: no Meta telemetry in the image; the Telemetry page says so | n/a |
| PRIVACY_DEVICE_PERMISSIONS (8) | hand tracking row follows HANDS; spatial data n/a (no cloud); eye and face n/a | blocked |
| PTC (2), QUEST_LINK (9) | n/a | n/a |
| ROOT (4) | Betta: Settings home tiles | done (earlier) |
| SOFTWARE_UPDATE (4) | Betta: Lineage build and Betta version shown in About (**done**); no update button | done |
| SOUND (4) | Android: touch sounds (**done**), mic mute via `AudioManager.setMicrophoneMute` in quick settings (**done**); notification sound is Betta's Notifications section | partly done |
| SYSTEM_ABOUT (7) | Android: build, LineageOS, Android and security patch versions, model, Betta version (**done**, About section); Wi-Fi MAC address and a licence line (no Meta terms to link; **done**); pairing code n/a | done |
| SYSTEM_DEVELOPER (8) | Android: USB debugging and wireless debugging (adb over Wi-Fi, port 5555, persists; **done**), MTP via USB config (next); Guardian pause and hand-tracking overrides follow the runtime; debug UI toggles are Betta flags | partly done |
| SYSTEM_POWER (4) | Android: screen-off time and keep-awake-while-charging (**done**); idle shutdown n/a on Lineage; auto wake needs the proximity sensor path | partly done |
| TEXT_PERSONALIZATION (2) | Android: `font_scale` (**done**) | done |
| TEXT_TO_SPEECH (2) | Android: TalkBack as accessibility service and the TTS engine, both through Android's own pages ("Accessibility services", "Text-to-speech", **done**) | partly done |
| TIPS_AND_SUPPORT (3) | n/a | n/a |
| TRACKED_KEYBOARD (9), TRACKED_KEYBOARD_MANAGE_SAVED (1) | n/a | n/a |
| VIRTUAL_ENVIRONMENT (3), VIRTUAL_ENVIRONMENT_CUSTOMIZATION (2) | Betta Home: environment picker (owned by the Betta Home thread) | blocked on Home |
| VIRTUAL_WORKSPACE_* (6) | n/a | n/a |
| VISION (6) | Android: colour filter (**done**), text size (**done**), TTS (next); contrast is a Betta theme value | partly done |
| VOICE_COMMANDS (13) | n/a | n/a |
| YOUR_ACTIVITY (3) | Betta: break reminder timer | next |
| **Total 274 items, 60 sections** | | |

## What this change added

- Helper commands `setting get|put`, `wifi on|off`, `bluetooth on|off`,
  `theme day|night|auto`, `get wifi|bluetooth|theme`, `adbwifi on|off` and `get adbwifi` ("on|off IP PORT"). Only keys in core's
  `AndroidSettings` list are accepted; each has a value pattern.
- `SettingCatalogue`: the kept items above marked done, grouped into Settings
  sections, with their stock ids from spec 24.
- Quick settings (spec 14) real Wi-Fi and Bluetooth switches are the next
  change: they use the same two helper commands.

## Not verified

Nothing here was run on a headset. `settings put`, `svc wifi`,
`svc bluetooth` and `cmd uimode night` as root on Lineage 17.1 are standard
Android 10 tools but unconfirmed on this image. The first thing to check on a
headset is each switch changing the real state, and whether Betta's UI picks
up `font_scale` and the theme.
