/* glTF animation sampler: pure maths, no GL, host-tested.
 * Rules from the libshell full read (quest1-DECOMP research/meta-os/
 * guardian-rewrite/ s7 row 209; firmware v50): sampler input must be float
 * keyframe times, interpolation LINEAR, STEP or CUBICSPLINE (case
 * insensitive; CATMULLROMSPLINE is read as a name too), target paths
 * translation, rotation, scale, weights. The decompile does not say how
 * CATMULLROMSPLINE evaluates, so it is treated as LINEAR here (guess).
 * Not wired into scene.c or the renderer yet. */
#ifndef BETTA_ANIM_SAMPLE_H
#define BETTA_ANIM_SAMPLE_H

#include <stdbool.h>
#include <stddef.h>

typedef enum { ANIM_LINEAR, ANIM_STEP, ANIM_CUBIC } AnimInterp;

/* Name as written in glTF/stock ("LINEAR", "step", "CUBICSPLINE"...); NULL or
 * unknown means LINEAR (glTF default). */
AnimInterp anim_interp_from_name(const char *name);

/* Wraps t into [times[0], times[n-1]] by looping. n >= 1; one key or a zero
 * length clip returns times[0]. */
float anim_loop_time(const float *times, size_t n, float t);

/* Samples a track of n keys at time t (already within range) into out[dim].
 * values: n*dim floats, or n*3*dim for ANIM_CUBIC (in-tangent, value,
 * out-tangent per key, glTF layout). rotation: dim 4 and values are
 * quaternions, interpolated by shortest-path slerp for LINEAR and
 * renormalised for CUBIC. Returns false on n == 0 or dim not 1..4. */
bool anim_sample(const float *times, const float *values, size_t n, int dim, bool rotation,
                 AnimInterp mode, float t, float *out);

#endif
