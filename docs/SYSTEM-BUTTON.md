# System button (spec 35)

Meta's runtime service decides what the Oculus button does and tells the shell
with the broadcast `com.oculus.vrshell.intent.action.LAUNCH`: a command word
(`start_shell` = home, `start_aui` = quick menu, `confirmQuit` = quit confirm)
plus an input word (`controllers` or `hands`).

**What the spec does not say:** which intent field carries each word. It was
read from the runtime, not from the shell. So `ShellLaunchReceiver` logs the
data and every extra (tag `BettaShellLaunch`, line `launch broadcast ...`) and
`core.SystemButton.parse` finds the words in any string field.

| Words found | Betta does |
| --- | --- |
| `start_shell` | routes `systemux://home` |
| `start_aui` | routes `systemux://quick_settings` (inferred) |
| `confirmQuit` | same as `start_aui`; no quit-confirm screen yet (inferred) |
| `controllers` / `hands` | logged only; no pointer-affordance switch yet |
| none | falls back to the normal launch target (`intent_data`, `uri`, data) |

The line `system button <cmd>/<input> -> <link>` shows what was routed. Nothing
here has run on a headset; the broadcast only reaches Betta when Betta, not
Meta's VrShell, receives it (spec 35 "For Betta").

## First headset check
`adb logcat -s BettaShellLaunch` with Betta as the shell, press the Oculus
button over an app, then hold it. Report the `launch broadcast` lines: they
settle which field holds the words.
