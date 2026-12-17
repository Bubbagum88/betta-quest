# Betta Settings: how the code is laid out

Written 2026-12-16. Covers `feature-settings`, the settings-related allowlists in `core`, the
settings commands in `xr-home`'s `RootHelper`, and the quick-settings switches. Status per stock
item (what is done, blocked or not applicable) is in [SETTINGS-LINEAGE.md](SETTINGS-LINEAGE.md);
this page is about the code. Nothing here was checked on a headset unless a PR says so.

Behaviour comes from quest1-DECOMP specs 05, 06, 08 and 24 to 28 (Settings), 14 (quick settings).
See also [PANEL-API.md](PANEL-API.md). Betta runs on LineageOS 17.1 (Android 10), where Meta's `oculuspreferences` does not exist, so each
stock item is done with an Android setting, a root-helper command, or a Betta preference.

## Modules

| Where | What it holds |
| --- | --- |
| `feature-settings` | The Settings screen: pages, sections, the catalogue. Depends on `core` only |
| `feature-quicksettings` | The quick-settings strip (clock, battery, volume) and the switch row (`Radios`) |
| `core` | Pure-Java allowlists and parsers: `AndroidSettings`, `SystemProps`, `Locales`, `TimeZones`, `AppCommands`, and `Helper` (the client that talks to the root helper) |
| `xr-home` | `RootHelper`, the process that runs the fixed commands as root |

## Categories and sections

Settings is laid out like the v50 stock panel (quest1-DECOMP spec 59 section 5, read from the
decompiled panel): the first page is a search bar over a grid of category tiles (System, Wi-Fi,
Guardian, Personalization, Storage, Apps, Notifications, Devices, Accessibility, Privacy). A tile opens its
category: a side nav lists its sections, with a round button back to the grid, and the content shows
one section under a toolbar title. A plain open shows the section last opened if that was under an
hour ago, else the grid (`SettingsReopen`, stock's rule). Sizes live in `SettingsStyle` (spec 59
numbers), colours come from the current theme.

`SettingsPages` defines the categories (`HOME`) and an index of entries for search. A section is a
`SettingsSection` (title plus a view). `SettingsFeature` builds every section and registers it with
`.add(pageId, id, title, section, keywords...)`; `pageId` is a category id or one of spec 08's old
page ids, which `SettingsPages.LEGACY` maps to a category (so old links such as
`systemux://settings/display/brightness` still open the same section, and a bare section id such as
`settings/brightness` works the way stock links do). The keywords feed search. A section can take the
`ShellHost` (`createView(context, host)`) when it must open something: Android pages go through
`host.startSystemActivity`, so in Betta Home they appear as a window inside Home instead of leaving
for Android's flat screen (see `LaunchContext` in `xr-home`).

### The catalogue (`SettingCatalogue`)

Most Lineage-backed items are data, not code. A `Group` is one section (page, id, title, keywords,
items). An item is built with one of four factories in `SettingItem`:

- `androidToggle` / `androidChoice`: an Android setting (`TABLE KEY`) with its on/off or choice values.
- `helperToggle` / `helperChoice`: a switch the helper has its own word for (`wifi`, `theme`, `adbwifi`, `timezone`, `locale`).

`CatalogueSection` draws a group: it reads every item in one helper start (`Helper.requestAll`),
draws a toggle or a choice for each, writes the changed one and re-reads. Item ids are the stock ids
from spec 24, so deep links stay the same. Current groups: Wi-Fi, Bluetooth, Theme and text, Night
light, Vision, Hearing, Sound, Do not disturb, Screen and charging, Language, Date and time,
Developer (USB and Wireless debugging).

To add an item: add it to a group in `SettingCatalogue`; if it is an Android setting, add its key and
value pattern to `AndroidSettings` first (the helper refuses anything not listed); add a line to
`SETTINGS-LINEAGE.md`; extend `SettingCatalogueTest`.

### Hand-written sections

Some pages need more than a switch: `AppsSection` (Manage apps: version, size, open, force stop,
clear data, uninstall, nine runtime permissions), `StorageSection` (free space against the headset's
nominal size, a 16 dp meter of apps / pictures / videos / downloads / system / free with a colour
legend, as the stock storage page draws it; rules in `StorageMeter`; "Manage storage": Show apps, videos, pictures or downloads
(`StorageKinds`), each with size and date in six orders (`StorageSort`, largest first by
default); select several and uninstall apps through the root helper or delete files through the
media index, after an in-place confirm; "Clear all app caches"), `AboutSection` / `AboutText` (software versions, legal line, Wi-Fi MAC address),
`AndroidPagesSection` (buttons that open Android's own pages: Developer options, Apps, Date & time,
App notifications, Default apps), and the older Betta sections (backlight, LED, pins, app names,
appearance, pairing, tweaks, telemetry switches).

Apps > App locks (`AppLocksSection`): filter All / Locked / Unlocked, Select all, a lock switch per
app and a bulk Lock / Unlock bar, each behind the device lock; state in service-applock; rules in
`AppLockList`.

## The root helper

`Helper.request` / `requestAll` start `RootHelper` through `su` and send one line per command over an
abstract socket. The helper accepts only fixed commands, and every argument is checked against a
pure allowlist in `core` before anything runs, so no free text ever reaches a shell. The full command
list is the class comment of `RootHelper`. The commands Settings uses: `setting get|put`, `wifi`,
`bluetooth`, `theme`, `adbwifi`, `get adbwifi`, `app stop|clear|uninstall`, `perm grant|revoke`,
`storage trim`, `timezone`, `locale`, `prop`, `get mac`.

Allowlist classes (all unit tested without Android): `AndroidSettings` (keys and value patterns,
including `font_scale`, `screen_off_timeout`, `zen_mode`, night-light and daltonizer keys),
`SystemProps` (read-only properties for About), `Locales` (16 tags), `TimeZones` (28 ids),
`AppCommands` (package pattern, protected prefixes such as `android.`, `com.android.`, `com.oculus.`,
and Betta's own, plus the nine permissions).

To add a helper command: add the allowlist in `core` with a test, add the `case` in `RootHelper`,
document the line in its class comment, then use it from `SettingItem` or a section.

## Export and import

`BackupSection` (Backup page) writes every Android-backed setting to `betta-settings.txt` in Betta's
external files folder and reads it back. The format and checks are in core's `SettingsFile`
(`SettingsFileTest`): one `table/key=value` line each; import accepts a line only if
`AndroidSettings` allows that key and value, so a file from anywhere can set nothing Settings could
not. `global/adb_enabled` is never exported or imported. Betta's own preferences (pins, names,
themes) are not in the file yet.

## Android's own pages

`AndroidPagesSection` lists buttons that open Android's pages through the host (a window inside
Home): Developer options, Apps, Date & time, App notifications, Default apps, Screen lock and
security, Accessibility services, Text-to-speech, Keyboards. A page is either an explicit component
(`Settings$...Activity`) or a standard `android.settings.*` action; `LaunchContext` resolves actions
to the component that answers them.

## Quick settings

`Radios` lists the switches in the row under the strip: Wi-Fi, Bluetooth, Wireless debugging (all
helper words), Do not disturb and Night light (Android settings via `Radio.android`). `readCommands`
reads them all in one helper start. Mic mute is separate: `QuickSettingsFeature.addMicSwitch` calls
`AudioManager.setMicrophoneMute` directly (normal permission `MODIFY_AUDIO_SETTINGS`, no root).
The Wi-Fi and Bluetooth shortcut buttons open Android's pages through the host. Hand tracking is not
there yet: it waits on the runtime.

## Wireless debugging

The switch sets `persist.adb.tcp.port` and `service.adb.tcp.port` to 5555 (empty for off) and restarts
`adbd`; `get adbwifi` returns the state plus the IP and port so the UI can show them. The property
change and adbd restart were tried live on the headset; a connection over Wi-Fi and persistence
across a reboot have not been tested.

## Tests

Pure rules run with plain `javac` and JUnit, no Android SDK: `AndroidSettingsTest`,
`SystemPropsTest`, `LocalesTest`, `TimeZonesTest`, `AppCommandsTest` (core), `SettingCatalogueTest`,
`AboutTextTest`, `SettingsTextTest`, `StorageMeterTest`, `StorageSortTest`, `StorageKindsTest` (feature-settings), `SettingsFileTest` (core), `RadiosTest` (quick settings). The Android
view code is only compiled in CI; none of it has run on a headset.

App lock rules: `AppLockListTest` (feature-settings).
