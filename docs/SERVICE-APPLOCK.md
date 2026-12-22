# App lock state (`service-applock`)

Stream 5 of the Meta rewrite plan: the state behind app lock (spec 57),
meaning which apps are locked and the master switch. It is kept under stock's
key names in Betta's settings store. Asking for the device lock is not this
module's job: core's `AppLock` still does that through its `Prompt` (Android's
credential screen, `DeviceLock` in the app) and calls this service only after
a correct entry. It hasn't been checked on a headset yet.

## On stock firmware

Ported from `lineage` (pinned at 73edb42). The three lock keys live in
Betta's own settings store (service-settingsstore), under stock's key names,
so Betta's store never touches Meta's VrShell keys. Nothing on main asks the
device lock yet (`core.AppLock` and the lock prompt are a later slice), so
nothing is locked by this PR. Not tested on a stock headset.

## Source

quest1-DECOMP spec 57 (SystemUX 455910822 and VrShell 455911078 string
index, firmware v50 `user-49845030443200410`): the three preference names,
the comma list format, the master switch turning on when an app is locked,
and the rule that an app is locked only when it is listed, the switch is on
and a device lock is set. Not read: VrShell's own launch-check code (spec 57
says so too).

## What it does

| Key | Type | Rule (stock) |
|---|---|---|
| `vrshell_launch_check_locked_apps` | string, default empty | Locked packages, joined by commas with no spaces. |
| `vrshell_launch_check_apps_lock_enabled` | boolean, default false | Master switch. Locking an app turns it on; unlocking never turns it off. |
| `vrshell_launch_check_launch_locked_app` | string | The app a launch is waiting on, written when a locked launch asks for the device lock. |

All three are declared user-scoped and writable, owned by Betta. Published
as `core.services.AppLocks`; started after the settings store.

core's `AppLock` uses the service when it runs. It reads the list from it,
checks locks with stock's three-part rule, saves through it, and writes the
launching app before asking for the device lock. A list `AppLock` saved in
its own preferences before is moved into the store once, then removed.
Without the service (another build, or another process), `AppLock` keeps its
old behaviour.

## Differences from stock

- **Betta enforces at its own launch step.** On Lineage there is no
  VrShell launch check, so the lock is only as strong as Betta's launcher.
  An app started another way (adb, another launcher) is not stopped.
- **Device lock is Android's keyguard** (PIN, pattern or password), not
  Meta's lock service.
- **Isolated flat process:** with `bettaIsolateFlat` on, the flat screen's
  process has no service and, after the one-time move, an empty old list.
  It's off by default; the fix is to read the store over IPC there, which
  waits for the store's binder (stream 6).
- **Not ported:** bulk lock (not in v50's menu), the feature flag,
  analytics, Meta's strings and icons.

## Headset check

Log tag `BettaAppLock`; it needs the settings store (same build). Lock one
app from the Library's app menu (enter the device PIN), then:

```
cd E:\Projects\quest1-root-project\tools\platform-tools
.\adb logcat -c
.\adb shell "su -c 'am broadcast -a io.github.bubbagum88.betta.action.PREFS --es cmd get --es key vrshell_launch_check_locked_apps'"
.\adb shell "su -c 'am broadcast -a io.github.bubbagum88.betta.action.PREFS --es cmd get --es key vrshell_launch_check_apps_lock_enabled'"
.\adb logcat -d -s BettaAppLock BettaPrefs
```

It passes when the log shows `started: declared 3 keys`, a `lock <package>:
list OK, switch OK` line, the list key reading that package, and the switch
reading true. Opening the locked app then asks for the PIN.

## Settings page

Apps > App locks (`feature-settings` `AppLocksSection`) is the stock Settings app lock
page on this service: filter All / Locked / Unlocked (kept in Betta's prefs as
`app_lock_filter`), Select all / Deselect all, one lock switch per app (most recently
used first, hidden apps left out) and a bulk Lock / Unlock bar for the selected apps.
Every change goes through core `AppLock`, so it asks for the device lock first; the bulk
bar asks once for all of them.
