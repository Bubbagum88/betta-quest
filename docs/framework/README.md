# Framework side of the app-as-panel hook

`0001-betta-panel-host.patch` is for `frameworks/base` on LineageOS 17.1
(`lineage-17.1`, Android 10). It makes system_server ask Betta
(`docs/PANEL-API.md`) before an app opens on the main display, and launch the
app on the display Betta returns.

Status: drafted, **not compiled and not run**. `git apply --check` passes
against `lineage-17.1`'s `ActivityStarter.java` and `SafeActivityOptions.java`
as of 2026-12-15. Nobody has built an image with it.

## What it does

- `ActivityStarter.execute()` calls `redirectToBetta()` first. That is before
  the window manager lock is taken; it has to be, because Betta creates a
  virtual display while the framework waits, and creating a display needs that
  lock (calling under it would stall for the whole timeout).
- `redirectToBetta()` leaves the launch alone unless: user 0, it is not a Home intent, and no launch display was
  already asked for.
- `BettaPanelHost` speaks Meta's display-resolver protocol (quest1-DECOMP
  spec 55): it binds action `com.oculus.Vr2dDisplayResolverService` in
  `io.github.bubbagum88.betta`, sends the one-way `onResolveDisplay` with its
  own callback, and waits at most 3.5 s for `onResult(displayId)`. On timeout
  it cancels through the signal the resolver handed over.
- An implicit start is resolved to a component first (`PackageManagerInternal.resolveIntent`, MATCH_DEFAULT_ONLY); if that gives no single match or the chooser, the launch is left alone. Betta is asked about the explicit component.
- If Betta answers a display id above 0, the launch gets that launch display.
  The options are rebuilt with the system's identity so the caller's own
  permissions do not matter.
- No answer, an error, or the default display all mean: open it as usual.

## Not done, and risks

- `onTaskRemoved` is never called, so an app that finishes itself leaves its
  empty window until the user closes it. Closing the window already ends the
  task, because Betta's display is made with destroy-content-on-removal; the
  framework needs no `onPanelClosed` listener for that.
- The task id is not known at this point, so Betta's one-window-per-task
  rule never triggers from this hook.
- The new display is private to Betta. Launching on it from the system relies
  on system_server holding `INTERNAL_SYSTEM_WINDOW`, which is how Android 10
  allows launches on displays the caller does not own. Untested.
- Both sides speak the protocol by hand (transaction codes from spec 55), so
  there is no AIDL to drift. `PanelHostService`/`IPanelHost` (PR 94) is no
  longer used by this patch.
- SELinux: system_server binding an app service may need a policy rule on the
  Lineage image. Not checked.
