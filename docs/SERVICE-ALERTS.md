# System alerts service (`service-alerts`)

Stream 5 of the Meta rewrite plan: the backend of stock's VR alert service
(overheat, fan and controller-heat warnings), as Betta's own code. It draws
nothing: it decides which alert is up and hands it to whatever draws it
(`core.services.Alerts`). Not yet checked on a headset.

## On stock firmware

Ported from `lineage` (pinned at 73edb42). `BettaApp` starts it only when
Meta's `com.oculus.vralertservice` is missing or disabled, so a stock headset
that still runs Meta's alerts never gets two alerts for one event; it turns on
by itself on a build or image that has replaced Meta's service. The package
check is ours, not read from Meta's code. Not tested on a stock headset.

## Source

quest1-DECOMP, firmware v50 `user-49845030443200410`:
- `com.oculus.vralertservice` versionCode 29: the receiver, the alert levels,
  the five alert screens and the critical-overheat service (Java, read).
- `oculus-system-services.jar`: the fan monitor and its thermal-HAL fan poll
  (Java, read).
- Not read: `services.jar` (`BatteryService`, `ThermalManagerService`, which
  send the battery and external-temperature broadcasts; the map says so, the
  thresholds they use were not read), and the alert app's resources (its two
  device switches' values and its wording).

Nothing of Meta's text, layouts or sounds is used; the wording is Betta's.

## What it does (stock's rules, kept)

Broadcasts it listens for (interop names, as stock sends them), from senders
holding `INTERNAL_SYSTEM_WINDOW` (system, root):

| Broadcast | Extras read | Alert |
|---|---|---|
| `com.oculus.intent.action.battery_overheat` | `thermal_status` | BATTERY_TEMPERATURE (critical) only at 6 (shutdown) |
| `com.oculus.intent.action.external_temp_overheat_warning` | `thermal_status` | at 6, or at 3+ when "warn at severe" is on: EXTERNAL_TEMPERATURE if the fan is checked and fine, else SOC_TEMPERATURE (critical) |
| `com.oculus.intent.action.fan_malfunction` | `EXTRA_MALFUNCTIONING`, `EXTRA_WARN_COUNT` (default 1) | FAN_MALFUNCTION when faulty; shown only for warning 1, and other system dialogs are closed first |
| `com.oculus.os.cm.REMOTE_THERMAL_SHUTDOWN` | `Event` | CONTROLLER_OVERHEAT unless the event is empty or contains "warning"; battery wording when it contains "battery" |

- **One alert at a time.** Severities: controller 1, fan 1, external 2,
  chip 3, battery 3. A new alert replaces the shown one only when it is
  *more* severe; equal is not enough.
- **Back to none** when the shown alert is dismissed or times out. Critical
  alerts never clear.
- **Timings:** controller alert closes itself after 10 s; the fan alert's
  dismiss button appears after 10 s; external temperature waits for dismiss;
  critical alerts have no button.
- **Fan monitor** (`FanDebounce`, for whatever reads the fan): a fault counts
  on the third reading in a row; each change is announced once; each new
  fault adds to the warning count.

Stock quirks kept on purpose (match first, improve later):
- A repeat fan fault (warning 2+) takes the fan level with nothing shown, so
  later controller and fan alerts stay hidden until a more severe alert or a
  restart.
- A normal fan reading while already normal does not reset the retry count.

## What differs on Lineage

- **Nothing sends stock's broadcasts on Lineage.** The service also listens to
  Android's thermal status (`PowerManager`) and feeds each change in as the
  external-temperature broadcast with that status. Whether Lineage's thermal
  HAL on the Quest 1 reports any status at all is unknown (the log says).
- **No battery-overheat source yet** (stock's comes from its patched
  `BatteryService`). The log prints the battery temperature.
- **No fan source yet.** `AlertService.fanReading(boolean)` is the hook for a
  fan watcher (stream 8).
- **No shutdown from Betta.** Stock rings and shuts down 30 s after a critical
  alert (needs `REBOOT`, which Betta's privapp list does not grant). Android's
  own thermal service shuts down at shutdown status; Betta only warns.
- **Device switches:** stock reads `config_checkFanMalfunction` and
  `config_showOverheatWarning` from its resources (values not read). Betta
  uses on and on (`AlertService.CONFIG`): the Quest 1 has a fan.
- **Drawing:** a UI module adds an `Alerts.Sink` and calls `Alerts.dismiss`.
  Until one does, the alert is a high-importance Android notification (Betta's
  toast slot shows it); swiping it away is a dismiss.
- **Dropped:** stock's telemetry event for each alert.

## Files

- `core/.../core/services/Alerts.java`: the contract (kinds, alert, sink).
- `service-alerts/.../AlertRules.java`: broadcast to decision (the table above).
- `AlertArbiter.java`: one alert at a time, severity, clear.
- `FanDebounce.java`: the fan monitor rule.
- `AlertService.java`: Android side (receivers, thermal listener, timers, log).
- `NotificationFallback.java`: the notification until a UI sink exists.
- Tests: `service-alerts/src/test/` (21 cases, one per table row and rule).

## Headset check

Log tag `BettaAlerts`; every broadcast logs its decision and reason. On the
Lineage image with this build of Betta installed (PowerShell, in the
platform-tools folder):

```
cd E:\Projects\quest1-root-project\tools\platform-tools
.\adb logcat -c
.\adb shell "su -c 'am broadcast -a io.github.bubbagum88.betta.action.ALERTS_DUMP'"
.\adb shell "su -c 'am broadcast -a com.oculus.intent.action.external_temp_overheat_warning --ei thermal_status 3'"
.\adb shell "su -c 'am broadcast -a com.oculus.os.cm.REMOTE_THERMAL_SHUTDOWN --es Event battery_shutdown'"
.\adb logcat -d -s BettaAlerts
```

Pass when the log shows `started:` (with thermal status and battery
temperature), the dump line, `EXTERNAL_TEMPERATURE` shown, and the controller
alert `not shown` (less severe than the one up). The headset shows the
external-temperature notification as a toast. Do not send `battery_overheat`
or status 6 on the headset: those raise a critical alert that cannot be
dismissed until Betta restarts.
