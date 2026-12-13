# Betta as a system app (Magisk module)

Step 1 of the system-replacement plan (quest1-DECOMP
`research/shell/betta-system-replacement-plan.md`). The module puts Betta in
`/system/priv-app/Betta` systemlessly, with a `privapp-permissions` list.
**Meta's SystemUX is not touched**: the module adds Betta next to it, it
doesn't swap it out. Quest 1 (monterey), Android 10, rooted with Magisk.

Status: built and tested on a PC only (`sh magisk/test/run.sh`). Not tried
on a headset yet.

## Files

| File | What it does |
| --- | --- |
| `build-zip.sh` | Makes the zip from a Betta APK. The permission list is generated from the APK's own requests (aapt2), so a missing entry can't stop the boot. |
| `module/customize.sh` | Install checks: Quest 1, API 29, the APK and list present, and no normal (user) copy of Betta installed. |
| `module/post-fs-data.sh` | At each boot, before Magisk mounts modules, decides whether Betta is mounted this boot (see Rollback). |
| `module/service.sh` | Marks the boot as completed. |
| `module/uninstall.sh` | When the module is removed: deletes the safe flag and ART's compiled code for Betta. |
| `preflight.sh` | Read-only checks to run on the headset before the first install. |
| `test/run.sh` | PC tests: the zip, each boot decision, the uninstall. CI runs it. |

## Rollback, from easiest to last resort

None of these needs Betta, Meta's SystemUX or the Magisk app to work.

1. **Safe flag (no root, no UI).** The adb shell user can write
   `/data/local/tmp`; apps can't.
   ```
   .\adb shell touch /data/local/tmp/betta-safe
   .\adb reboot
   ```
   Betta isn't mounted while the file exists. `.\adb shell rm /data/local/tmp/betta-safe`
   and a reboot turn it back on. Works over USB even when Wi-Fi isn't up,
   because adbd starts before the Android framework.
2. **Automatic.** If 2 boots in a row never reach `sys.boot_completed`,
   the third boot comes up without Betta and stays that way until
   `/data/adb/modules/betta_system/tripped` is deleted (root) or the module is
   reinstalled.
3. **Remove the module.** Magisk app, or
   `.\adb shell su -c "touch /data/adb/modules/betta_system/remove"` and a
   reboot (needs the adb shell's root grant set to Forever).
4. **Magisk's own escapes**: `.\adb wait-for-device shell magisk --remove-modules`
   (removes every module and reboots), or Magisk's safe mode at boot.

Removing the module leaves nothing behind: the module's folder holds all of
its state; `uninstall.sh` deletes the safe flag and the compiled code; and
Android deletes Betta's package entry and data at that boot when it finds
the system app gone. Anything Betta itself writes (for example secure
settings, once it has `WRITE_SECURE_SETTINGS`) is Betta's job to undo.

## Before the first install

- Run `preflight.sh` (above) and keep its output. It answers:
  - `ro.control_privapp_permissions`: with `enforce`, a privileged platform
    permission missing from the list stops system_server at boot. The list
    is generated, so this can't happen, but it says how strict the headset is.
  - the protection level and declaring package of every `com.oculus.*`
    permission: which of Meta's permissions a priv-app can get. Only those
    declared by `android` with `privileged` are covered by the list.
  - the Magisk version (the safe flag relies on Magisk reading `skip_mount`
    after `post-fs-data.sh` runs).
- Uninstall the normal Betta app first (`customize.sh` refuses otherwise).
  Its pins and settings go with it.
- Have adb on port 5555 working before the reboot.

## Preflight result (isaac's Quest 1, 2026-12-01, read-only)

- `ro.control_privapp_permissions=enforce`. A privileged permission from
  `android` that's missing from the list would stop the boot, which is why
  the list is generated from the APK.
- Magisk 30.7 (30700). It reads `skip_mount` and `system/` again after
  `post-fs-data.sh`, so the safe flag and the mode take effect the same boot.
- Meta's own permissions are declared by `oculus.platform`, not `android`, so
  the privapp list doesn't gate them. A priv-app gets every
  `signature|privileged` one, and any system app gets every
  `signature|preinstalled` one (`READ_SETTINGS`, `WRITE_SETTINGS`,
  `MANAGE_LOCKSCREEN`, `RENDER_SYSTEM_UI`...).
- Every `com.oculus.*` permission Meta's SystemUX asks for (34) is
  `signature|privileged`, `signature|preinstalled` or `normal`. None is
  signature-only, so Betta's build in SystemUX's place can hold all of them.
  The signature-only ones it can't get are `MANAGE_CUSTOM_PIN`,
  `OBSERVE_PRIVACY_INDICATORS`, `BIND_VR2D_DISPLAY_RESOLVER_SERVICE`,
  `com.oculus.horizon.permission.ACCESS` and `GUARDIAN_USER_CONTROL`, and
  SystemUX asks for none of them.
- Stock SystemUX: uid 10037, no shared user, `/system/priv-app/SystemUX`
  (with an `oat/` folder, which `.replace` hides too).
- Betta is installed as a normal app (`/data/app`). It has to be uninstalled
  before the module is flashed.

## Known limits

- **Signing key.** CI signs with a fixed private key from the repository's
  secrets (the committed debug key when the secret isn't set, as in local
  builds). Don't flash a module whose APKs are signed with a different key
  over an installed one: a system app whose key changes between module
  versions is a risk at boot (what Android 10 does was not checked). When
  the key changes, remove the module and reboot before flashing the new
  one (not tested yet).
- **Updates go through a new module zip**, not `adb install`: an `adb
  install` over a system app becomes a data copy that stays as a normal app
  when the module is removed.

## Swapping Meta's SystemUX and Betta (betta mode)

The module has two modes, in `/data/adb/modules/betta_system/mode`:

- **meta** (default, and after every module install): Betta in
  `/system/priv-app/Betta`, next to Meta's SystemUX.
- **betta**: Meta's `/system/priv-app/SystemUX` is hidden (`.replace`) and
  Betta's system build, package `com.oculus.systemux`, is mounted there with
  its own generated permission list. Only when the zip was built with that
  build (`build-zip.sh BETTA.apk OUT.zip BETTA-SYSTEMUX.apk`); without it,
  betta mode falls back to meta.

```
.\adb shell su -c "echo betta > /data/adb/modules/betta_system/mode"
.\adb reboot
```

Back to Meta's SystemUX with no UI: the safe flag (Rollback, 1). The module
also goes back by itself: in betta mode `service.sh` checks, after the boot,
that `com.oculus.systemux` is running and kept the same pid for 30 s; if not,
it writes `tripped`, and the **next** boot is Meta's. It never reboots on
its own: hold the power button, or `.\adb reboot`.

Every switch between Meta's SystemUX and Betta's (mode, safe flag, tripped,
or removing the module from betta mode) clears PackageManager's parse cache
(`/data/system/package_cache`) and the compiled code for
`/system/priv-app/SystemUX` before Android starts. Both APKs carry the same
timestamp, so without that Android kept the old one's cached parse after a
rollback (2026-12-05). Android rebuilds the cache, so that boot is a little
slower. `last_boot.log` in the module's folder says when it happened.

**Contract with Betta's system build.** It keeps its files in
`app_betta/` and `shared_prefs/betta_*.xml` inside `com.oculus.systemux`'s
data folder and nowhere else there. Meta's files in that folder stay as
they are. In meta mode, and after the module is removed, those Betta files
are deleted, so Meta's SystemUX gets its folder back as it was.

What the takeover can't do on its own (read from the v50 decompiles,
quest1-DECOMP `meta-apps/*/NOTES.md`, `research/meta-os/ipc-map.md`,
`research/shell/vrshell-dock-host.md`):

- VrShell's native `libshell.so` names ~20 **well-known panels** (the dock bar
  `AnytimeUIAndroidPanelService`, Library, Settings, Quick settings,
  Notifications...) by class under `com.oculus.systemux`. Taking the package
  name is what lets Betta answer those names.
- VrShell then accepts a well-known panel only from uid 1000 or a
  Meta-signed APK. Stock SystemUX has no `sharedUserId` (manifest), so it
  passes by Meta's signature, which our build can't have. **QuestEnhancer's
  `SystemServerPanelTrust` hook must be on**, or VrShell disconnects every
  replaced panel. VrShell is 32-bit and can't be hooked, so the hook runs in
  `system_server` and makes PackageManager report a trusted certificate for
  `com.oculus.systemux`. It needs QuestEnhancer beta.6+, Vector scope
  `system` (not `android`: `cli scope add org.codeberg.anonymous950.questenhancer system/0`),
  `su -c resetprop persist.qe.betta_dock_trust 1`, and a reboot. Seen
  working on 2026-12-05 (VrShell logged `isTrusted=true` for all three
  panels).
  That includes the system-dialog panel (`AndroidDialogPanelService`),
  which is where Guardian's "confirm play area" prompt is drawn: without
  the hook a headset that needs Guardian set up stays stuck in setup with no
  dock (2026-12-05 try 1; quest1-DECOMP spec 45). `service.sh` now counts
  these refusals (`Expected APK 'com.oculus.systemux' to be signed with
  trusted certificate`, logged by VrShell's `PanelServiceConnection`) like
  crashes: 3 in the first 10 minutes write `tripped`, so the next boot is
  Meta's SystemUX.
- Android 10 accepting a system app whose signature changed at boot is
  expected (it is how OTAs replace system apps) but not checked on this
  headset.
- Other hard-coded uses of the name (Meta's apps only): VrShell sends
  `com.oculus.systemux.action.SET_SCREENSHOT` and allows the package in two
  notification lists; Store opens `ActiveTaskBarActivity` by component name;
  OCMS leaves it out of library queries. Betta's build answers what it needs.

## Betta Home as Android's home (experimental, plan step 6a)

Meta's home is ShellEnv (`com.oculus.shellenv`, Android's HOME activity).
`home-slot.sh` (in the module, or pushed anywhere) makes Betta Home the
home and gives it back. It works with Betta as a user app too.

```
cd E:\Projects\quest1-root-project\tools\platform-tools
.\adb -s 192.168.1.95:5555 push home-slot.sh /data/local/tmp/
.\adb -s 192.168.1.95:5555 shell su -c 'sh /data/local/tmp/home-slot.sh status'
.\adb -s 192.168.1.95:5555 shell su -c 'sh /data/local/tmp/home-slot.sh on'
.\adb -s 192.168.1.95:5555 shell su -c 'sh /data/local/tmp/home-slot.sh off'
```

- `on` turns on Betta's hidden HOME entry (`HomeSlot`, off in the APK) and
  makes it the preferred home in the same step, so Android's home chooser
  (invisible in VR) never shows. If Android doesn't then pick Betta Home,
  it undoes itself. It refuses if ShellEnv isn't installed.
- Undo with no root: `.\adb -s 192.168.1.95:5555 shell pm disable io.github.bubbagum88.betta/io.github.bubbagum88.questshell.HomeSlot`
  (not yet tried on the headset), or uninstall Betta.
- With the module installed, the safe flag (`/data/local/tmp/betta-safe`)
  also gives the home back to ShellEnv at the next boot.
- While Betta Home is the home, Meta's VrShell panels (dock, Library,
  quick settings) are expected NOT to show: ShellEnv hosts them over a
  private Meta channel that Betta Home doesn't serve (spec 34, from the
  decomp thread). Betta Home shows Betta's own screen instead. What the
  Oculus button does then is not known. Try `on` only with adb connected.
