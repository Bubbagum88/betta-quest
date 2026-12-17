# Guardian rewrite: decomp → Betta

Betta's Guardian is rewritten from a line-by-line read of Meta's v50
Guardian (firmware `user-49845030443200410`): Guardian.apk 50.0.0.198.257
(code 455911167) and its `libguardian.so`, plus VrShell's Guardian client
in `libshell.so` (455911078). The read covered every function in 17 slices,
about 190k lines, one row per function. The checklists are in the project
files (`guardian-env-rewrite/checklist-*.md`) and go to quest1-DECOMP as
specs. Here the rules are written in our own code; no Meta code or assets.

"read" = seen in the decompile. "inferred" = from names or sizes. Numbers
stored as read-only constants in the binary are not printed by the
decompile; those are marked "constant not read" until a constants dump of
`libguardian.so` is made.

## Done in this change

| Stock piece (read) | Betta | Notes |
|---|---|---|
| Paint grid: 256 x 256, 1.6 in cells, origin cell 128, clamp [3, 252] | `core/GuardianPaint` | read |
| 5 x 5 soft brush, 255 within 1 cell, 0 at 2 cells, cells only grow | `GuardianPaint.stroke` | read |
| Flood fill of the outside, walls > 32, unreached cells = 255 | `GuardianPaint.fill` | read; Betta seeds the whole border ring |
| Marching squares, outer ring = 0, side interpolation | `GuardianPaint.outline` | read; level 0.5 inferred |
| Rings joined end to end (1e-4), winding made positive | `GuardianPaint.outline` | read; Betta keeps the largest ring |
| Ring simplification | `GuardianPaint.simplify` | Douglas-Peucker inferred; Betta's tolerance 1 cm, raised to fit 64 points |
| Trace → play area | `PlayArea.fromTrace` now uses the paint grid | replaces Betta's own 10 cm tile guess |
| State word 1/2 bits, how each is computed | `GuardianState`, `GuardianSystem.word1/word2` | read |
| First setup step per mode (0 roomscale, 1 stationary, 2 forced, 3 floor only, 4 adjust) | `GuardianSystem.firstStep` | read |
| Wake broadcast at most every 10 s, timer resets when not needed | `GuardianSystem.Waker` | read |
| Shell state 0 DORMANT .. 4 INITIALIZING_DIALOGS, 15-frame hold-off | `GuardianSystem.Shell` | read |

## Next (checklist rows already read)

- Boundary engine in monado-quest1: signed distance (positive inside),
  per-device trigger for head and both hands (`d <= T`, head T default 0.5 m;
  speed term constant not read), outside when d < -0.25 m, far outside when
  d < -6 m, timed force-show fade `(end-now)/(end-start)`, state words in
  `/dev/q1track/playspace`.
- Largest play-area box (STAGE bounds): chords with step max(1, n/50), sides
  at least 0.9144 m, largest area, yaw snapped to a quarter turn.
- `guardian_settings.json` v6 and `guardian_info.json` v6 (meshData is
  anchor-local xyz) as Betta's own store; config ids 1, 2, 6, 7, 8, 10, 13,
  16, 17, 19, 20 with their clamps.
- Tracking-loss machine (Settling 1.5 s, TrackingLost, ProlongedLoss,
  Relocalizing with dots, OsDialog wins) and the setup dialogs' action words
  (`startSetup`, `setFloorHeight`, `resetFloorHeight`, `startBoundaryMode`,
  `completeDrawing`, `setupComplete`, `selectStationary`, `stationaryComplete`,
  `stationaryToRoomScale`, `confirm`, `forceSetup`, `cancel`).
- Wall/floor drawing in xr-home: wall red at 0.40 m fading out by 0.45 m with
  a band at 0.20-0.22 m, floor rings 0.45/0.65/1.1/1.35 m, 7 tile rows, U
  repeating a whole number of times round the loop.

## Not on Quest 1

Spatial anchors, plane trackers, room capture, desk/couch surfaces,
intrusion detection, directional passthrough and the reality tuner.
