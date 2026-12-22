# Settings store (`service-settingsstore`)

Stream 5 of the Meta rewrite plan: Betta's own stand-in for stock's settings
store (the `settingsserver` daemon behind the `oculuspreferences` tool and the
framework's `PreferencesManager`). Headless. Not yet checked on a headset.

## On stock firmware

Ported from `lineage` (pinned at 73edb42). On stock, Meta's own settings
service keeps serving `oculuspreferences`; Betta's store sits beside it and
answers only Betta's own broadcast (`io.github.bubbagum88.betta.action.PREFS`,
senders need `INTERNAL_SYSTEM_WINDOW`), so it cannot change a Meta setting.
Nothing on main reads it yet. Not tested on a stock headset.

## Source

quest1-DECOMP, firmware v50 `user-49845030443200410`:
- `meta-native/lib64_libpreferencesservice.so` (Ghidra C, read): the schema
  reader (key info builder), the database tables, set/get/reset refusals, the
  default-override property, migrations, dump.
- `meta-apps/framework/com.oculus.os.platform` (Java, read):
  `PreferencesManager` (typed get/set, "current" user, per-user calls, reset,
  listeners, the type list) and the `oculus.internal.IPreferencesService`
  transaction codes.
- Not read: how a package hands its schema in (the app-info inquirer side),
  the full permission table meaning (values 0-3), and the owner-change request.

## Stock's rules, as Betta keeps them

- **Keys exist only when declared.** A package declares keys in a schema list:
  `{"add":true,"schemas":[{"packageName":..,"contents":[{"key","type","default",
  "scope","hasWritePermission","isOwner"}]}]}`. An entry without `key`, `type`
  or `default` is skipped. (Read.)
- **Types**, in stock's order: integer, double, string, long, boolean, float.
  (Read: Java enum and schema reader.)
- **Defaults** are read as C does: integers and longs with `strtol` (`"12abc"`
  is 12, `"abc"` is 0), doubles with `strtod` and printed with six decimals
  (`1.5` is `1.500000`). (Read.)
- **`persist.ovr.prefs_default.<key>`** overrides a schema's default. (Read.)
- **Scopes:** `system` is one value for the device; `crossUser` and anything
  else are per user. (Read: three scope values 0/1/2. Which name is 2 is
  inferred from the string's length, "crossUser".)
- **Refusals:** an undeclared key, a call with the wrong type, a caller without
  write permission. (Read: the log lines.) **Who may write:** the owner, any
  package when the key has `hasWritePermission`, and the OS (`android`,
  `system`, `root`). (Inferred from the fields; stock's 0-3 permission table
  was not decoded.)
- **Reset** clears the stored value, so the default shows again. (Read.)
- **Listeners** hear the keys that changed. (Read: listeners table by key.)
- **Ownership:** a key another package owns is left as it is; the owner
  declaring it again replaces its default, scope and write rule, and a type
  change drops stored values. (Inferred.)

## Betta's changes

- Stored as one JSON file (`settingsstore.json` in Betta's device-protected
  files), saved half a second after a change, instead of SQLite per user.
- Writes through the text API are checked strictly (`"six"` for an integer is
  refused, `BAD_VALUE`); stock's typed setters can't send that.
- Dropped: telemetry events, legacy-key migration, the `CrashReporterService`
  and version keys stock injects.
- Not yet: a binder service for other apps (`oculus.internal.IPreferencesService`
  under the same name is stream 6's, framework side). Today only Betta's own
  process uses it, through `core.services.Preferences`.

## Use from Betta's code

```java
Preferences p = Preferences.Holder.get();   // null until started
p.read("some_key", Preferences.Type.BOOLEAN, Preferences.CURRENT_USER);
p.write(context.getPackageName(), "some_key", Preferences.Type.BOOLEAN, "true", Preferences.CURRENT_USER);
p.listen(keys -> { ... }, "some_key");
```

A module declares its keys with `PreferenceStore.apply` (a schema list as above).

## Headset check

The root-only command broadcast stands in for `oculuspreferences`; `am
broadcast` prints the reply as `data=`. Log tag `BettaPrefs`.

```
cd E:\Projects\quest1-root-project\tools\platform-tools
.\adb logcat -c
.\adb shell "su -c 'am broadcast -a io.github.bubbagum88.betta.action.PREFS --es cmd schema --es json {\"schemas\":[{\"packageName\":\"test\",\"contents\":[{\"key\":\"betta_test\",\"type\":\"integer\",\"default\":\"7\"}]}]}'"
.\adb shell "su -c 'am broadcast -a io.github.bubbagum88.betta.action.PREFS --es cmd set --es key betta_test --es value 5'"
.\adb shell "su -c 'am broadcast -a io.github.bubbagum88.betta.action.PREFS --es cmd get --es key betta_test'"
.\adb shell "su -c 'am broadcast -a io.github.bubbagum88.betta.action.PREFS --es cmd reset --es key betta_test'"
.\adb shell "su -c 'am broadcast -a io.github.bubbagum88.betta.action.PREFS --es cmd dump'"
.\adb logcat -d -s BettaPrefs
```

Pass when: `schema: took [betta_test]`, `set betta_test: OK`, `get` shows 5,
after `reset` the dump shows `value=7`, and after restarting Betta
(`.\adb shell am force-stop io.github.bubbagum88.betta`, then open Home)
`get` still answers (the file was saved). The quoting of the schema line may
need adjusting in PowerShell; the `set`/`get` lines are the ones that matter.
