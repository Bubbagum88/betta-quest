# Quick-settings state (`service-quicksettings`)

Stream 5 of the Meta rewrite plan: the state behind the quick-settings panel
(spec 14), with no drawing. A UI reads and sets it through
`core.services.QuickSettings`. It hasn't been checked on a headset yet.

## On stock firmware: off by default

Ported from `lineage` (pinned at 73edb42). On stock, Meta's own services also
handle mic mute and do not disturb, so `BettaApp` starts this service only
when its switch is on. The default is off here (on Lineage it is on); the
owner can flip the default later. The switch is the boolean `quicksettings`
in Betta's `services` preferences file (`betta_services` in the systemux
build). There is no Settings row for it yet (a row belongs to the Settings
slice); until then, set it as root and restart Betta. Not tested on a stock
headset.

## Source

quest1-DECOMP, firmware v50 `user-49845030443200410`:
- SystemUX 455910822, quick-settings view model (Java, read): which key each
  toggle uses, the do-not-disturb off rule, the volume slider maths, and the
  controller battery rule. Spec 14 already lists these.
- `com.oculus.micservice` (Java, read): `mic_muted` drives Android's
  microphone mute, and the mic is also muted while the headset's power
  manager reports state 3.
- Framework `SettingsManager` (Java, read): it is a thin layer over the
  preferences store, so these keys belong in Betta's settings store
  (`service-settingsstore`).
- Not read: what power state 3 is (the VR power manager's states), and how
  brightness reaches the runtime.

## What it does

| Control | Where | Rule (stock) |
|---|---|---|
| Mic mute | `mic_muted` (boolean, default false) | Android's microphone is muted when it is true. Stock also mutes while power state is 3. |
| Do not disturb | `do_not_disturb` | Turning it off also sets `immersive_do_not_disturb` to false. |
| Hand tracking | `hand_tracking_enabled` | Stored only. Controller battery rows hide while it is on. |
| Volume | Android media stream | Shown on a 0-255 slider: stream/max x 255, and back with rounding. |

The keys are declared under their stock names, as booleans defaulting to
false, writable by other packages, so any app that reads Meta's names
finds them.

## Differences from stock

- **Volume maths:** the decompile shows the stream-to-slider step as whole
  number division (so the slider reads 0 until the volume is full). That is
  probably a decompile artefact of Kotlin's float division. Betta uses float
  maths, so every stream step survives a round trip (tested).
- **Mic sleep rule not ported:** Lineage has no VR power manager. Power state
  3's meaning wasn't read, so only the user's switch mutes the mic for now.
- **Do not disturb is mirrored into Android's (ours).** On stock it is a
  setting of its own. Betta keeps `do_not_disturb` and Android's
  interruption filter in step both ways: on sets Android's priority-only
  mode, off sets "all", and Android's own switch (or any app) changing the
  filter sets `do_not_disturb` (turning it off clears the immersive key, as
  stock's off rule does). A stricter Android mode (alarms only, total
  silence) counts as on and is left alone. At start the stored switch wins.
  So Android's apps and Betta's toast rules (`feature-notifications` reads
  Android's filter) follow the quick-settings switch with no UI change.
  Setting Android's filter needs do-not-disturb access; without it Betta
  logs once and only follows Android.
- **Left out:** brightness (waits for stream 8's display service), night
  shift, Guardian, reset view, display mode, captions, direct touch, face
  and eye tracking, fitness, Link, assistant. Those belong to the runtime,
  are flag-gated, or need an account (spec 14).
- No telemetry.

## Headset check

Log tag `BettaQs`. It needs the settings store (same build).

```
cd E:\Projects\quest1-root-project\tools\platform-tools
.\adb logcat -c
.\adb shell "su -c 'am broadcast -a io.github.bubbagum88.betta.action.QS_DUMP'"
.\adb shell "su -c 'am broadcast -a io.github.bubbagum88.betta.action.PREFS --es cmd set --es key mic_muted --es value true'"
.\adb shell "su -c 'am broadcast -a io.github.bubbagum88.betta.action.PREFS --es cmd set --es key mic_muted --es value false'"
.\adb shell "su -c 'am broadcast -a io.github.bubbagum88.betta.action.QS_DUMP'"
.\adb shell cmd notification allow_dnd io.github.bubbagum88.betta
.\adb shell "su -c 'am broadcast -a io.github.bubbagum88.betta.action.PREFS --es cmd set --es key do_not_disturb --es value true'"
.\adb shell settings get global zen_mode
.\adb shell cmd notification set_dnd off
.\adb shell "su -c 'am broadcast -a io.github.bubbagum88.betta.action.PREFS --es cmd get --es key do_not_disturb'"
.\adb logcat -d -s BettaQs BettaPrefs
```

It passes when the log shows `started: declared 4 keys`, the dump line with
volume as `n/255` and the stream numbers, then `microphone muted (Android
reports true)` and `microphone on (Android reports false)`. For do not
disturb: `Android do not disturb on (filter 1 -> 2)`, `zen_mode` printing 1,
then after `set_dnd off` the line `do_not_disturb false from Android's filter
1` and the get returning false.
