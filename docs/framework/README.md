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
- `redirectToBetta()` leaves the launch alone unless: user 0, the intent resolves to an activity (implicit ones are resolved),
  not a Home intent, and no launch display already asked for.
- `BettaPanelHost` keeps one binding to Betta's `PanelHostService` and calls
  `requestPanel` on a worker, waiting 150 ms at most. The first launch after
  boot only starts the binding and opens as usual.
- If Betta answers a display id, the launch gets that launch display. The
  options are rebuilt with the system's identity so the caller's own
  permissions do not matter.
- No answer, an error, or -1 all mean: open it as usual.

## Not done, and risks

- `onTaskRemoved` is never called, so an app that finishes itself leaves its
  empty window until the user closes it. Closing the window already ends the
  task, because Betta's display is made with destroy-content-on-removal; the
  framework needs no `onPanelClosed` listener for that.
- The task id is always -1 (the task does not exist yet at this point), so
  Betta's one-window-per-task rule never triggers from this hook.
- The new display is private to Betta. Launching on it from the system relies
  on system_server holding `INTERNAL_SYSTEM_WINDOW`, which is how Android 10
  allows launches on displays the caller does not own. Untested.
- The interface is spoken by hand (transaction 1 = `requestPanel`, the first
  method of `IPanelHost`). Adding a method before it in the AIDL breaks this.
- SELinux: system_server binding an app service may need a policy rule on the
  Lineage image. Not checked.
