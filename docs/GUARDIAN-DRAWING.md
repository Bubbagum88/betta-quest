# Guardian boundary drawing rules

`xr-home/src/main/cpp/guardian_draw.c` holds the numbers Meta's Guardian uses
to draw the boundary, rewritten from the full read of libguardian.so
(firmware v50 `user-49845030443200410`, Guardian.apk 50.0.0.198.257, code
455911167; rows in quest1-DECOMP `research/meta-os/guardian-rewrite/`,
slices s1 row 22 and s2 rows 19, 52, 55, 56). Betta's look stays its own;
only the rules are copied.

**Nothing draws with it yet.** Home's boundary is still the plain cyan line
from PR 189. Switching it over is a visual change, so it waits until Home
passes on a headset and the next change can be captured there.

## Rules (read from the decompile)

| Piece | Rule |
|---|---|
| Wall tint | Distance d to the nearest of headset and both controllers. Red at d <= 0.40 m, fading linearly to none at 0.45 m. A ring band at 0.20 to 0.22 m. |
| Floor ring | r1 = 0.45 + 0.3w, r2 = 0.65 + 0.3w, r3 = 1.1 + w, r4 = 1.35 + w; alpha = smoothstep(r1, r2, d) - smoothstep(r3, r4, d). |
| Grid lines | Per axis edge = abs(fract(t + 0.5) - 0.5); blend fg to bg by line thickness and hole size. |
| Boundary line | 1 - smoothstep(fade, 0.5, abs(v - 0.5)) across the strip. |
| Marker | Solid inside 0.02 m, fades from 0.15 to 0.35 m. |
| Wall mesh | 7 tile rows; U along the loop scaled so the texture repeats a whole number of times. |
| Lit tiles | A device lights row r when it is within reach of the wall plane, along the segment (widened by its radius) and its height is in the row band widened by the same radius. |
| Draw order | Floor plane, floor pointer, walls, scan, controllers, UI, text; each only when its alpha > 0. |

## Not known yet

The decompile does not print read-only constants. These are parameters in
`GdWallParams` with Betta guesses until the libguardian.so constants dump
(quest1-DECOMP `tools/dump_so_constants.py`) gives the real values: U per
metre, row height, reach, lit radius, row band offsets, and the
"keep this subdivided point" distance. Stock also splits each wall edge into
up to 8 steps on a curve the decompile does not show; Betta keeps corners
only rather than guess a curve that could push the wall outside the play
area.

## Tests

`sh xr-home/test/run.sh` runs `guardian_draw_test.c` (values worked by hand
from the rules above). No headset test.
