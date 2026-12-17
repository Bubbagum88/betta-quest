# Floor and play area on LineageOS

On Meta's OS, Guardian and the MR service own the floor and the boundary.
On Lineage, Meta's trackingservice has neither: its origin is wherever the
head was when it started. Monado on the Quest 1 (monado-quest1 PR 7,
`src/xrt/drivers/quest1/quest1_track_shm.h`) now keeps a floor and a boundary
that Betta sets, the way Guardian does: touch the floor, then draw the
outline.

## Interface (from the Monado thread, not yet headset-tested)

- Betta writes one command per line to `/dev/q1track/playspace-cmd`. Monado
  applies it within about 250 ms and empties the file.
  - `floor Y`: the floor is at height Y in STAGE now. Monado then moves STAGE
    so the floor is at 0. Send the controller's floor-touch y minus the
    controller's own height above the floor.
  - `floor_reset`
  - `boundary X Z X Z ...`: up to 64 points on the floor.
  - `boundary_clear`
- Monado rewrites `/dev/q1track/playspace`: `version 1`, `floor_set 0|1`,
  `lift_m F`, `bounds_m W D`, `boundary X Z ...`. The boundary is given in the
  current STAGE space, so read it again after a recenter. The boundary stays
  fixed in the room, and a recenter moves STAGE.
- `xrGetReferenceSpaceBoundsRect(STAGE)` returns the centred rectangle inside
  the boundary's bounding box.
- Monado reads the command file and then truncates it, so a line appended
  between those two steps is lost. The helper writes each line in one
  `write()` call. The setup flow must read the status file afterwards
  (`floor_set`, boundary point count) and resend anything that didn't take.
- Both reset when trackingservice restarts, because there is no saved room
  map yet.

## In Betta

- `core/Playspace.java` builds and checks every line, and parses the status
  file (unit-tested in `PlayspaceTest`).
- The root helper's `playspace LINE` appends one checked line to the command
  file. `get playspace` returns the status file with its lines joined by `|`.
  The helper writes because SELinux may keep an app from writing to `/dev`.
- `core/PlayArea.java` turns a traced path into the outline (tiles, flood
  fill, edge loop, smoothing; the guardian-boundary spec's steps).

## Setup flow (Home)

A Guardian route (`systemux://guardian/...`) that Meta would handle opens
Betta's "Play area" panel in Home when Meta's Guardian (`com.oculus.guardian`)
isn't installed, which is the case on Lineage. The steps live in
`core/GuardianSetup.java` (unit-tested), and the panel is
`app/GuardianSetupFeature.java`:

1. **Set the floor.** Touch the floor with the right controller, then select
   Set floor with the left. This sends `floor (gripY - 0.05)`. The 5 cm from
   grip to floor is inferred, not measured, so check it on a headset.
2. **Draw.** Select Start and walk the edge of the clear space with the right
   controller held low. Its STAGE x and z are sampled every 50 ms and kept
   at 5 cm spacing. Finish turns the trace into an outline (`PlayArea`). A
   trace under 1 m² or one that doesn't close is refused.
3. **Confirm or Redo.** Confirm sends `boundary ...` (thinned to 64 points).

After each send the panel reads `get playspace` and resends once if the
change didn't take. Home reads the controllers in STAGE through
`HomeRenderer.stageGrip` (PR 186), while drawing stays in LOCAL.

## Drawing the boundary

Home draws the boundary Monado reports as a cyan line on the floor and a
fainter one 1 m up (`home.c`, the overlay part of the line pass, so it also
shows over a game). The points are in STAGE, and each frame Home locates
STAGE in its drawing space and moves them there. Home loads the boundary
once at start (`get playspace`, Lineage only) and again after the setup
panel confirms one.

Not done yet: the boundary is always shown. The guardian-boundary spec
fades the wall in near the edge (radii 0.2/0.22/0.4/0.45 m). That comes
once the line has been seen on a headset.

## Headset check (Lineage, root, Monado drop17 or later)
```
cd E:\Projects\quest1-root-project\tools\platform-tools
.\adb -s 1PASH9A44Q9415 shell "ls -lZ /dev/q1track/; cat /dev/q1track/playspace"
.\adb -s 1PASH9A44Q9415 shell "su -c 'am broadcast -a com.oculus.vrshell.intent.action.LAUNCH -n io.github.bubbagum88.betta/io.github.bubbagum88.questshell.ShellLaunchReceiver -d systemux://guardian/setup'"
.\adb -s 1PASH9A44Q9415 shell "cat /dev/q1track/playspace"
```

## Guardian route words (GuardianRequest)

`core/GuardianRequest` maps each `systemux://guardian/<word>` to what it
starts, from the libshell.so read (quest1-DECOMP
`research/meta-os/guardian-rewrite/` s7 row 99, s6 row 4; spec 45 section 4).
On Lineage, Home now opens the Play area panel only for words that start a
setup Betta can do (`setup`, `roomscale-setup`, `switch-roomscale`,
`guardian-adjust-floor`). `guardian-clear-history` sends `boundary_clear` to
Monado and redraws. Everything else (`update_state`, `stationary-setup`,
`adjust-setup`, `passthrough-on-demand`, the scene words) is logged under
`BettaHome` and ignored; before, any of them opened the panel.

Headset check (not done): `su -c am start -a android.intent.action.VIEW -d systemux://guardian/update_state`
should not open the panel; `adb logcat -s BettaHome` shows "guardian route ignored".

## Settings, tracking loss and setup dialogs (from the Guardian read, 2026-12-17)

Rewritten from the line-by-line read of v50 Guardian (quest1-DECOMP
`research/meta-os/guardian-rewrite/`), behaviour only:

- `core/GuardianSettings`: `guardian_settings.json` v6, config ids 1, 2, 6, 7,
  10, 13, 16, 17, 19, 20 with stock's clamps (trigger distances at most 1 m;
  unknown ids and calls while Guardian is off return -1). Head trigger
  0.5 m is read; the hand, stationary and velocity defaults are Betta's
  until a constants dump of `libguardian.so` gives stock's.
- `core/GuardianTracking`: put on / lost / relocalising screens, black
  variant (Lineage has no passthrough): settle 1.5 s, prolonged loss after
  1.5 s more (tracking-lost dialog over black, exits only when tracking
  returns), loading dots while relocalising, a system dialog wins.
  Reason priority: too dark > too bright > no texture > lost.
- `core/GuardianDialogs`: each Quest 1 setup dialog's buttons as stock's
  action words (`setFloorHeight`, `startBoundaryMode`, `completeDrawing`, ...),
  `cancel` only when cancellable, and the size check after drawing
  (under 1 m a side: failed; under 2 m: not optimal; stock's own thresholds
  are not printed, these are the sizes its text states).
