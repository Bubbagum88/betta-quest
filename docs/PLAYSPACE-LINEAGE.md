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

Next: Home's setup flow (touch the floor, trace, confirm) and drawing the
boundary. Both need the controller's pose in STAGE, which Home doesn't
track yet (Home draws in LOCAL).

## Headset check (Lineage, root, Monado drop17 or later)
```
cd E:\Projects\quest1-root-project\tools\platform-tools
.\adb -s 1PASH9A44Q9415 shell "ls -lZ /dev/q1track/; cat /dev/q1track/playspace"
```
