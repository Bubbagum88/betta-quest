# Betta's modules: what each one holds

One short section per Gradle module on the `lineage` branch, written from the
code as it is. Spec numbers are quest1-DECOMP `research/shell/specs/`; see
[SPEC-PARITY.md](SPEC-PARITY.md) for what is done against them. Nothing here is
tested on a headset unless another doc says so.

**The rule that holds it together:** a `feature-*` module uses only `core`, never
another feature, so any feature can be left out of a build. Anything specific to
Meta's firmware sits in `core` behind a marked adapter (`MetaShell`,
`MetaPreferences`, `PanelLink`, `PanelSocket`); the rest works on any Android.

## core

Pure rules plus the shared Android plumbing, with unit tests next to the pure
parts. Groups of classes:

- **Features and screen:** `ShellFeature` (one part of the shell), `ShellHost`
  (what the window offers a feature), `ShellScreen` (the features stacked, fed
  the app list; shown in the 2D window and in Betta Home), `Slot` (the system
  surfaces).
- **Looks:** `Layouts` and `ShellLayout` (`ClassicLayout` for the Quest 1/2
  arrangement, `NavigatorLayout` for Quest 3, `StackedLayout`), `Themes` and
  `Theme` (colours, shapes, type, density; a theme only says how things look),
  `ThemeApply`. Layout and theme are separate settings.
- **Apps:** `Catalog` (the Library from Android's package manager alone, no
  store or account), `AppEntry`, `AppCustom` (hide and rename), `Pins`/`PinOrder`,
  `Recents`/`RecentOrder`, `Usage`, `AppLock` (spec 57), `AppMenu`.
- **Routing (spec 44):** `Route` parses a link, `ShellRouter` decides what to do
  (pure), `ShellDispatcher` carries it out on a `ShellNav`, `ShellDestination`
  names the screens, `LaunchTarget` reads shell launch broadcasts (specs 29, 46).
- **Panels (specs 11, 17, 47):** `PanelGeometry` (window size in pixels per
  degree), `PanelEnvironment`, `PanelInput`, `PanelSurfaceDrawer`; `PanelLink`
  and `PanelSocket` are the stock VrShell panel contract, unused on Lineage and
  kept for merges from `main`.
- **Root and settings plumbing:** `Root` (`su -c`), `Helper` (talks to Betta's
  root helper in xr-home), `AndroidSettings`, `AppCommands`, `Locales`,
  `TimeZones`, `SystemProps`, `MetaPreferences`, `HomeEnvironments`. Commands
  are built from fixed options only; no typed text reaches a shell.
- **Overlay and Guardian (specs 42, 45):** `OverlayFlow`, `OverlayFlowController`,
  `GuardianState`, as pure models.
- **Controller test:** `controllertest/MappingSession` and `TrackState` read the
  pose daemon's file `/dev/q1track/poses` (layout in `TrackState`).

## feature-library
The app grid with search, filter, sort (`LibraryQuery`) and the "new" mark
(`LibrarySeen`), spec 01 and 15.

## feature-dock
Pinned apps in order, then recents (spec 02), in a layout and style the user
picks (spec 07). A new dock layout is a class implementing `DockLayout`, listed
in `DockLayouts.ALL`.

## feature-quicksettings
Clock, battery, volume, and the Wi-Fi, Bluetooth and wireless-debugging switches
(`Radios`, through the root helper); mic, do not disturb and hand tracking are
Meta-store toggles (`MetaToggles`, stock only).

## feature-settings
Settings laid out as stock (spec 08): home, pages, search (`SettingsPages`), one
class per section (`SettingsSection`). Android-backed items come from
`SettingCatalogue` (specs 24 to 27); root sections (`RootSection`,
`HelperSection`: fan, LED, backlight, pairing, adb) run named commands; others:
About, Appearance (layout and theme), Apps, Storage, notifications rules, button
remapping (`ButtonMapping`, spec 21), QuestEnhancer's fixes (`TweakCatalog`).
See [SETTINGS-LINEAGE.md](SETTINGS-LINEAGE.md).

## feature-notifications
Betta's own notification listener (`BettaNotificationListener`), the list panel
and the toast slot (`NotificationHub`, `NotificationRules`, `ToastQueue`; spec
13). Needs notification access; the panel has a button for it and a root grant.

## feature-profile, feature-files, feature-sharing
Account-free profile (spec 16), the headset's captures (spec 22), and taking a
photo or recording through the headset's media service (spec 22).

## service-alerts (system services, stream 5)
Headless: stock's overheat, fan and controller-heat alert rules, handed to any
`core.services.Alerts` sink (a notification until a UI draws them). Started
from `BettaApp` in the main process. See [SERVICE-ALERTS.md](SERVICE-ALERTS.md).
`service-*` modules use only `core`; UI modules adopt their contracts in
`core.services`, never the service module itself.

## service-settingsstore (system services, stream 5)
Headless: Betta's settings store with stock's preferences-service rules
(declared typed keys, defaults, scopes, write rules, reset, listeners), published
as `core.services.Preferences`. Started from `BettaApp` in the main process. See
[SERVICE-SETTINGSSTORE.md](SERVICE-SETTINGSSTORE.md).

## service-quicksettings (system services, stream 5)
Headless: the quick-settings state (spec 14). Mic mute, do not disturb and hand
tracking are kept under stock's key names in the settings store, mic mute is
applied to Android's microphone, and media volume uses stock's 0-255 scale. It is
published as `core.services.QuickSettings` and started after the store. See
[SERVICE-QUICKSETTINGS.md](SERVICE-QUICKSETTINGS.md).

## service-ime (system services, stream 5)
Betta's Android input method (spec 30). It draws nothing: it asks a
`core.services.Keyboard` sink (Home's keyboard panel) to open a keyboard, and
types what that keyboard submits, with stock's backspace, action-key and next
rules. Declared in its manifest; Android binds it once it is enabled and chosen.
See [SERVICE-IME.md](SERVICE-IME.md).

## service-library (system services, stream 5)
Headless: the app library. Installed, launchable apps from Android's package
manager, rebuilt when packages change, with stock's library column names. It is
published as `core.services.Library` and served read-only by a content provider
at `<app id>.library` (full rows for root/system, three public columns for
anyone). See [SERVICE-LIBRARY.md](SERVICE-LIBRARY.md).

## service-applock (system services, stream 5)
Headless: app lock state (spec 57). The locked list, master switch and
launching app under stock's key names in the settings store, published as
`core.services.AppLocks`. core's `AppLock` asks for the device lock and uses it
for the list. See [SERVICE-APPLOCK.md](SERVICE-APPLOCK.md).

## feature-dialogs, feature-destination, feature-contextmenu
System-dialog host (spec 18), pause/prelaunch screen (spec 19), floating app
menu (spec 23). Partial: see the parity table.

## app
The Android app: `HomeActivity` (Betta Home as the HOME app), `MainActivity` (the
flat fallback), `DockBar` (the universal bar, spec 51), `HomeContent` (the panel's
body with the controller test), `ControllerTestContent`, the panel host service
and display-resolver service (framework launches, see
[PANEL-API.md](PANEL-API.md)), `ShellLaunchReceiver`, `Features.java` (the
window's feature list) and `PanelFeatures.java` (each panel's).

## xr-home
Betta Home: the OpenXR client and its Java side. See
[HOME-RENDERING.md](HOME-RENDERING.md).

## xr-probe
A developer tool: what an OpenXR runtime offers a non-Meta app. Writes
`xr-probe.txt` and logs under `BettaXrProbe`.

## hidden-api, xposed-api, system-hooks
`hidden-api` holds compile-only stubs of Android's hidden classes. `xposed-api`
is a vendored compile-only stub for LSPosed. `system-hooks` is the experimental
LSPosed module for stock firmware (install over `com.oculus.systemux`, panel
trust); it is not used on Lineage.

## Not modules
`docs/` (plans and maps), `tools/` (`lineage-image.sh` builds the image files
from CI's release APK; `smoke-test.ps1`), `.github/workflows/build.yml` (CI:
tests, builds, names the APK `betta-r<run>-<sha>`, image files artifact; its
Gradle cache is written from `main` and `lineage`, and Maven Central is reached
through Google's mirror first because Central answers CI with 429).
