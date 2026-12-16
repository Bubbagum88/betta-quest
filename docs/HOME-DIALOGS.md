# System dialogs in Betta Home (Lineage)

On stock, VrShell asks Betta's dialog panel to show a dialog. On Lineage
there is no VrShell, so Betta Home shows them itself.

- **Where they come from:** a `systemux://dialog/<name>` route, from Home's
  own links or the shell launch broadcast (`ShellLaunchReceiver`). The router
  turns it into a `SystemDialog`, and `HomeScreens.showSystemDialog` opens it.
- **What draws it:** the same `DialogFeature` as the stock build, fed a
  `dialogShow` command for `common_system_dialog_<name>` (dashes become
  underscores). It sits on its own panel in front of the main panel, 384 px
  wide (the stock 384 dp at Home's 160 dpi) with no control bar. A new
  dialog replaces the one showing (spec 18: one at a time).
- **The answer:** the result closes the panel. A checkbox, switch or list
  change (`autoClose` false) keeps it up. A confirmed (`continue`) dialog that
  held a launch then runs that launch.
- **Logs:** `BettaHomeUi` lines `dialog show`, `dialog command`,
  `dialog confirmed`, and `BettaHome` `screen system_dialog opened/closed`.

Not yet: anything on Lineage that sends a dialog by itself, and a panel
height that follows the content (320 px for now).

## Headset check (needs root, because the receiver is permission-gated)
```
cd E:\Projects\quest1-root-project\tools\platform-tools
.\adb -s 1PASH9A44Q9415 shell "su -c 'am broadcast -a com.oculus.vrshell.intent.action.LAUNCH -n io.github.bubbagum88.betta/io.github.bubbagum88.questshell.ShellLaunchReceiver -d systemux://dialog/app_launch_blocked_controller_required'"
```
A "controller required" card should appear in front of the Library. Cancel
and OK should both close it.
