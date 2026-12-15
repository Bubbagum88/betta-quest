# Betta system hooks (experimental, module-free install route)

An LSPosed module that runs in **system_server** (scope *System Framework*).
It lets Betta's build take the `com.oculus.systemux` slot **without** the
`betta_system` Magisk mount, by installing a Betta-signed APK over Meta's
system SystemUX.

This is an experiment on its own branch. The `betta_system` Magisk module
(with its auto-rollback watcher) stays as the fallback until a headset test
proves this route.

## Why system_server, and why root is still needed

VrShell is 32-bit; Zygisk injects only the 64-bit zygote, so a hook can't live
in VrShell. Every check this route defeats is in PackageManager, which runs in
system_server (64-bit) — reachable here. "No Magisk module" is **not** "no
root": the headset still needs Magisk + Zygisk + LSPosed/Vector so this module
loads into system_server.

## What it does (both scoped to `com.oculus.systemux` only)

1. **Panel trust** (`PanelTrustHook`) — VrShell's first-party panel check reads
   the panel package's signature from PackageManager and only talks to a
   Meta-trusted cert (quest1-DECOMP, `com.oculus.vrshell` `securityutil`). The
   hook makes PackageManager report a trusted cert for `com.oculus.systemux`, so
   VrShell keeps Betta's dock, dialog and control-bar panels. The cert is a real
   Meta public cert read at runtime from a donor app on the headset (preferring
   `com.oculus.vrshell`); no private key is used. This is the job QuestEnhancer's
   `SystemServerPanelTrust` did, written fresh.
2. **Install signature bypass** (`InstallSignatureBypassHook`) — Android 10
   refuses to install an APK over a system app whose signing cert differs
   (`PackageManagerServiceUtils.verifySignatures`). The hook lets that one update
   through for `com.oculus.systemux`. This check runs again when system_server
   re-scans the updated system app at **every boot**, so the hook must survive
   the boot re-scan, not only the first install — that is what the headset test
   has to prove.

Both are gated by `persist.betta.systemux_slot=1`, so the module is idle until
Betta is deliberately put in that slot. Everything is logged under the tag
`BettaSystemHooks` (one build, not one probe per rebuild).

## Install and test (rooted Quest 1, nothing here changes the headset yet)

```
# 1. Install and enable the module, give it the System Framework scope
.\adb install -r betta-system-hooks-r<run>-<sha>.apk
#    (enable in LSPosed Manager, tick "System Framework", reboot)

# 2. Arm the hooks, install Betta over Meta's SystemUX, reboot twice, verify
.\tools\run-headset-test.ps1 -SystemuxApk betta-systemux-r<run>-<sha>.apk
```

`run-headset-test.ps1` (in this folder's `tools/`) does steps 2–4 in one run —
arms `persist.betta.systemux_slot`, installs the systemux APK, reboots twice
(waiting for `sys.boot_completed` after each one instead of a fixed sleep),
checks `pm path com.oculus.systemux` after each reboot, and saves the filtered
`BettaSystemHooks` / `verifyFirstPartyUID` logcat lines to a timestamped file.
Run it from the folder that holds `adb.exe`, same as any other `.\adb`
command. It only reports the result — manual steps are still below if you'd
rather run them one at a time:

```
# 2. Arm the hooks
.\adb shell su -c 'resetprop persist.betta.systemux_slot 1'

# 3. Install Betta over Meta's SystemUX and reboot twice
.\adb install -r betta-systemux-r<run>-<sha>.apk
.\adb reboot          # first boot: does the update survive the re-scan?
.\adb reboot          # second boot: still there?

# 4. Check it held, and the panels are trusted
.\adb shell pm path com.oculus.systemux      # should point at /data, not /system
.\adb logcat -d | grep -E 'BettaSystemHooks|verifyFirstPartyUID'
```

Roll back with no root and no UI:

```
.\adb shell pm uninstall com.oculus.systemux   # Meta's /system copy returns
```

## Status

- Trust hook: the same approach is proven on-device (QuestEnhancer, 2026-12-05).
- Install bypass and boot-rescan survival: **unproven**, headset test pending.
- `verifySignatures` is the method hooked; if a run shows the update is refused
  before it runs, scope `compareSignatures` too (it carries no package name, so
  it needs the live-vs-incoming cert pair — see the code comment).
