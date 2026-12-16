# Which process runs what

Betta is one APK and, by default, **one process**. This page says what that
costs, what a split can and cannot buy today, and the one switch that exists.

## Default (and what CI builds)
Everything runs in `io.github.bubbagum88.betta`: Betta Home (`HomeActivity` and
its native OpenXR renderer), the shell screen and every feature, the
notification listener, the panel host and display-resolver services, and the flat
fallback. The root helper is already separate: it is a `su` child process
(`RootHelper`), not part of the app.

Why it is one process: Home's renderer and its UI share state in memory.
`HomeRenderer` draws Betta's views on a `VirtualDisplay` and feeds touches back;
`PanelHostService` finds the live renderer through a static (`HomeRenderer.current`);
the notification hub (`NotificationHub`) is filled by the listener and read by the
panel's views, all on the main thread. Moving any of those apart needs an IPC
contract that does not exist yet.

## The switch: `-PbettaIsolateFlat=true`
Builds the app with `MainActivity`, the flat fallback screen, in its own process
(`io.github.bubbagum88.betta:flat`). Off by default; with it off the manifest's
process name is the app's own, so nothing changes.

What it buys: Betta Home's native renderer is the part most likely to take the
process down (a crash in `home.c` kills everything in its process). With the flag
on, the flat screen is not in that process, so a flat screen already open
survives a Home crash.

What it does not buy: after a Home crash Android starts the HOME app again, which
is Home, not the flat screen; the flag does not make HOME fall back. It is a
containment step, not a recovery one.

What it costs (why it is not the default):
- A second process is a second copy of the app's memory (`BettaApp`, features,
  caches).
- The flat screen's notification list stays empty: the listener fills
  `NotificationHub` in the main process only.
- `SharedPreferences` (pins, themes, hidden apps) are cached per process, so a
  change made in Home is not seen by the flat screen until it restarts, and the
  other way round.

Not measured on a headset; no crash or memory numbers exist.

## What a real split would be
Put the XR renderer in its own process and the UI (virtual displays, features) in
the main one, passing each panel's `Surface` over Binder and touches back, with a
small AIDL contract. A crash in `home.c` would then end the renderer only, which
the UI can restart. That is a redesign, not a flag; the layering rule (standard
OpenXR, Android services, the pose shared-memory file) is what keeps it possible.
