/* Guardian boundary drawing rules, rewritten from the full read of
 * libguardian.so (quest1-DECOMP research/meta-os/guardian-rewrite/, slices
 * s1 row 22, s2 rows 19/52/55/56; spec research/meta-os/specs/
 * guardian-boundary.md). Numbers only: Betta draws with its own look.
 *
 * Pure C with no GL so it runs in host tests (xr-home/test/run.sh). Nothing
 * in home.c calls this yet: the boundary drawing change waits for the
 * headset pass of Home (betta-home-environments hold).
 *
 * "read" = the number is in the decompile. "inferred" = our reading of how
 * it is used. Parameters marked "unknown" are read-only constants the
 * decompile does not print (DAT_ addresses); their defaults here are Betta
 * guesses until the libguardian constants dump fills them in. */
#ifndef BETTA_GUARDIAN_DRAW_H
#define BETTA_GUARDIAN_DRAW_H

#include <stdbool.h>

/* Hermite step as GLSL smoothstep: 0 at e0, 1 at e1 (clamped). */
float gd_smoothstep(float e0, float e1, float x);

/* Wall tint near a tracked device (s2 row 19, read). d = distance in m from
 * the wall point to the nearest of headset and both controllers.
 *   warn: 1 within 0.40 m, falls linearly to 0 at 0.45 m (wall turns red).
 *   band: 1 inside the 0.20..0.22 m ring (hard edges inferred). */
#define GD_WALL_WARN_NEAR 0.40f
#define GD_WALL_WARN_FAR 0.45f
#define GD_WALL_BAND_IN 0.20f
#define GD_WALL_BAND_OUT 0.22f
float gd_wall_warn(float d);
float gd_wall_band(float d);
/* Nearest of up to 3 tracked points (x, y, z each) to p; valid[i] false skips
 * one. Returns 10000 (Guardian's "no distance") when none are valid. */
float gd_nearest_device(const float p[3], const float dev[][3], const bool valid[], int n);

/* Floor ring around a tracked point (s1 row 22, read):
 *   r1 = 0.45 + 0.3 w, r2 = 0.65 + 0.3 w, r3 = 1.1 + w, r4 = 1.35 + w
 *   alpha = smoothstep(r1, r2, d) - smoothstep(r3, r4, d)
 * d = floor-plane (x, z) distance; w = the point's extra radius. */
float gd_floor_ring_alpha(float d, float w);

/* Grid line alpha on a (u, v) lattice (s1 row 22, read): edge = |fract(t +
 * 0.5) - 0.5| per axis, blend from fg (on a line) to bg (between lines) by
 * thickness and hole size. delta stands in for the shader's 0.5*|fwidth|. */
float gd_grid_alpha(float u, float v, float thickness, float hole, float fg, float bg, float delta);

/* Soft line across a strip (boundary line shader, read):
 * 1 - smoothstep(fade, 0.5, |v - 0.5|), v across the strip in 0..1. */
float gd_line_alpha(float v, float fade);

/* Point marker (stationary centre / controller cursor, read):
 * solid inside 0.02 m, fades from 0.15 to 0.35 m. Returns the weight the
 * grid alpha is multiplied by (1 inside the solid dot). */
#define GD_MARK_SOLID 0.02f
#define GD_MARK_INNER 0.15f
#define GD_MARK_OUTER 0.35f
float gd_marker_weight(float d);

/* ---- Wall mesh (s2 rows 55, 56) ---- */

#define GD_WALL_ROWS 7     /* read: "Invalid number of baseTileEdges_" unless 7 */
#define GD_WALL_SUBDIV 8   /* read: each edge in up to 8 steps */

typedef struct {
    float uPerMetre;     /* unknown (DAT_00233630); texture repeats per metre */
    float wholeEps;      /* unknown (DAT_00233520); repeat count already whole */
    float keepEps;       /* unknown (DAT_002335a0); subdivided point kept when this far off the edge */
    float rowHeight;     /* unknown (DAT_0023363c); m per tile row */
    float reach;         /* unknown (DAT_00233610); m from the wall plane a device lights tiles */
    float minRadius;     /* unknown (sqrt DAT_002335c4); lit radius at the wall plane */
    float rowLow;        /* unknown (DAT_00233600); row band bottom offset */
    float rowHigh;       /* unknown (DAT_0023354c); row band top offset */
} GdWallParams;

/* Betta's guesses for the unknowns (documented in docs/GUARDIAN-REWRITE.md). */
GdWallParams gd_wall_defaults(void);

/* Builds the wall's base loop from a closed boundary of n >= 3 (x, z) points.
 * Every corner is kept and the closing point (same place as the first) is
 * written last with the full U. U runs along the loop at uPerMetre and is
 * scaled so the texture repeats a whole number of times (read). Stock also
 * splits each edge into up to GD_WALL_SUBDIV steps and keeps a step only when
 * it lies more than keepEps off the straight edge; the curve those steps sit
 * on is not in the decompile, so Betta keeps the corners only (a guessed
 * curve would push the wall outside the play area). out gets (x, z, u)
 * triples; returns the count, 0 if n < 3 or it would pass maxOut. */
int gd_wall_loop(const float *xz, int n, const GdWallParams *p, float *out, int maxOut);

/* Whether a tracked point lights the tile of row r (0..6) on a wall segment.
 * planeDist = signed distance from the segment's plane, along = position
 * along the segment (m from its start), segLen = segment length, yRel =
 * height above the floor. Rule (s2 row 55, read; constants unknown):
 *   |planeDist| <= reach, dist = sqrt(minRadius^2 + planeDist^2),
 *   -dist <= along <= segLen + dist, and
 *   rowHeight*r + rowLow - dist <= yRel <= rowHeight*(r+1) + rowHigh + dist. */
bool gd_tile_lit(const GdWallParams *p, float planeDist, float along, float segLen, float yRel, int r);

#endif
