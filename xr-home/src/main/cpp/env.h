// Betta Home's environment: what is drawn behind the panels. Today that is
// Betta's own dome, made here from nothing (a sky, stars and a floor), so
// no one else's art is needed. A user's own home, read from their headset
// (spec 48), is drawn through this same interface.
#ifndef BETTA_ENV_H
#define BETTA_ENV_H

#include <stdbool.h>

typedef struct Env Env;

/** Needs a current GLES 3 context. Null on failure (the caller keeps its grid). */
Env *env_create(void);
/**
 * Draws the environment into the bound framebuffer. skyMvp has the view's
 * rotation only (the sky never gets nearer); worldMvp is the full view.
 */
void env_draw(Env *e, const float *skyMvp, const float *worldMvp, float floorY);
/**
 * Draws the home in the scene file at path (spec 48) in place of the dome.
 * Needs the GL context. A null path, or a file that cannot be read, goes
 * back to the dome; err (when not null) gets the reason. True when the
 * scene is now the one drawn.
 */
bool env_set_scene(Env *e, const char *path, char *err, unsigned errSize);
void env_destroy(Env *e);

#endif
