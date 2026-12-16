# Ways out of Betta Home to the flat Android screen

Written 2026-12-16 from the code (not from a headset). The goal: every app and
page opens in a Betta window inside Home; a flat screen is only for VR apps
(they take the view themselves). Each path below logs one line containing
`escape` under the tag `BettaHome`:
`adb logcat -d -s BettaHome | findstr /i escape`.

| Path | Goes flat when | Status |
| --- | --- | --- |
| Launcher start (tile, dock pin, recents, Settings > Apps) | no root helper, no free panel, or the root launch fails (all logged `escape:`) | windowed otherwise |
| Settings pages (`android.settings.*` action) | the action has no resolvable page | windowed otherwise (resolved like any implicit start) |
| Start with options (`startActivity(intent, options)`) | same rules as a plain start (was always flat before) | fixed here |
| Uninstall, share, open-file (`ACTION_DELETE`, `SEND`, `VIEW`) and any other start that resolves to an activity | an extra that can't be marshalled (a binder or file descriptor), or the same rules as a launcher start | windowed: the whole intent goes to the root helper (`intent` command), an implicit one is resolved first, and a chooser opens in the window |
| Notification tap and notification buttons | always: the app's own PendingIntent starts on display 0 | open: needs the framework launch hook (PANEL-API.md) |
| Other apps starting activities (not through Betta) | always, until the framework hook lands | open: framework hook |
| Meta pages (`MetaShell`, destinations Betta has no screen for) | always | by design on stock; nowhere to go on Lineage |
| Device lock (`UnlockActivity`, the keyguard check) | always | open |
| VR apps | by design: they take the view | n/a |
| Setup failed (no OpenXR runtime) | Home opens Betta's flat screen | by design, a fallback |

Not found in code (needs a headset to rule out): BACK/HOME key handling in
windows, and a panel's own "open in new window" links.
