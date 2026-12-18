# App library (`service-library`)

Stream 5 of the Meta rewrite plan: the app list behind the Library, built
from Android's package manager with no store, account or Meta server. A UI
reads it through `core.services.Library`, and other apps can read it from a
content provider that uses stock's paths and column names. It hasn't been
checked on a headset yet.

## On stock firmware

Ported from `lineage` (pinned at 73edb42). On stock, Meta's own OCMS still
serves the real library, and Betta's provider sits beside it under Betta's own
authority (the app id plus `.library`, so `com.oculus.systemux.library` in the
systemux build). Nothing on main reads it yet; it is the contract the Library
screen adopts when Betta takes over that role. Not tested on a stock headset.

## Source

quest1-DECOMP, firmware v50 `user-49845030443200410`:
- OCMS 455911499 (Java, read): the library provider's paths (`apps`,
  `apps/<package>`), its caller rule (root or trusted Meta apps only), the
  library table's column names, how the `status` column is written (the app
  status name, so an installed app reads `INSTALLED`), and the public
  provider's three columns (`platform`, `head_tracking`,
  `system_ui_as_overlay_mode`) open to every app. The interface reference is
  `research/meta-os/specs/interfaces/ocms.md` sections 4.1 and 4.2.
- Guardian 455911167 (Java, read): Guardian asks the public provider for the
  running app and reads `platform` (`ANDROID` means a flat app) and
  `head_tracking` (`REQUIRE_3DOF`, `ALLOW_6DOF`, `REQUIRE_6DOF`, else
  unknown).
- Not read: what values `system_ui_as_overlay_mode` and `install_status`
  take (they come from Meta's store), and every reader of the full rows.

## What it does

- Lists every enabled app that has a launcher activity or a VR-category
  activity (`com.oculus.intent.category.VR`), except Betta. That is the same
  rule as core's `Catalog`, so the Library and this list agree.
- Keeps the list in memory and rebuilds it 300 ms after a package is added,
  removed, changed or replaced, so a burst of broadcasts (an update) gives
  one rebuild. Then it tells `Library` watchers and the provider's observers.
- Provider `content://io.github.bubbagum88.betta.library` (the app id plus
  `.library`, read only):

| Path | Who | Columns |
|---|---|---|
| `apps`, `apps/<package>` | root, system, Betta | `package_name`, `name`, `latest_version_code`, `latest_version_name`, `installation_size`, `status`, `install_status`, `platform`, `head_tracking`, `system_ui_as_overlay_mode`, then Betta's own `is_vr`, `is_system`, `installer`, `first_install_time`, `last_update_time` |
| `public/apps`, `public/apps/<package>` | anyone | `platform`, `head_tracking`, `system_ui_as_overlay_mode` |

  An unknown package gives no cursor (null), as stock does.

## How values are worked out (ours)

Stock fills these columns from Meta's store. Without a store, Betta reads
the app's manifest:

| Column | Rule |
|---|---|
| `platform` | `ANDROID_6DOF` for a VR app (VR-category activity, or Gear VR mode `vr_only`/`dual`), `ANDROID` for a flat app. |
| `head_tracking` | VR app requiring `android.hardware.vr.headtracking`: `REQUIRE_6DOF`; declaring it as optional: `ALLOW_6DOF`; otherwise `UNKNOWN`. We never guess `REQUIRE_3DOF`. |
| `status` | Always `INSTALLED`: only installed apps are listed. |
| `install_status`, `system_ui_as_overlay_mode` | null (no source). |

## Differences from stock

- **Our own authority, not `com.oculus.ocms.library`.** Claiming Meta's
  authorities would stop Betta installing on a stock headset where OCMS
  owns them. On Lineage, pointing Meta's names at this provider belongs to
  stream 6 (framework), if any app still needs them.
- **Every installed app, not entitlements.** Stock lists what the account
  owns; Betta lists what is installed and launchable.
- **Dropped:** install, uninstall, download, refetch, assets, cloud backup,
  entitlement checks, the "unofficial app" warning, telemetry, every Meta
  server call. Installs and uninstalls are Android's own (the Library's
  uninstall already uses Android's dialog).

## Headset check

Log tag `BettaLibrary`.

```
cd E:\Projects\quest1-root-project\tools\platform-tools
.\adb logcat -c
.\adb shell "su -c 'am broadcast -a io.github.bubbagum88.betta.action.LIBRARY_DUMP'"
.\adb shell "su -c 'content query --uri content://io.github.bubbagum88.betta.library/apps'"
.\adb shell content query --uri content://io.github.bubbagum88.betta.library/public/apps
.\adb shell content query --uri content://io.github.bubbagum88.betta.library/apps
.\adb logcat -d -s BettaLibrary
```

It passes when the log shows `built N apps in M ms` and one dump line per
app, the root query prints full rows with `status=INSTALLED`, the plain
public query prints three columns per app, and the last plain `apps` query
is refused with a SecurityException (adb shell is not root).
