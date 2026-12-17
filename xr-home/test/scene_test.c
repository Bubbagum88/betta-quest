// PC test for scene.c: loads the fixture and checks the arrays against values worked out by hand.
#include "../src/main/cpp/scene.h"

#include <math.h>
#include <stdio.h>
#include <string.h>

static int failures;
#define CHECK(c) do { if (!(c)) { printf("FAIL line %d: %s\n", __LINE__, #c); failures++; } } while (0)
static int near_(float a, float b) { return fabsf(a - b) < 1e-5f; }

int main(int argc, char **argv) {
    if (argc < 3) return 2;
    char err[128] = "";
    Scene *s = scene_load_file(argv[1], err, sizeof err);
    CHECK(s != NULL);
    if (!s) { printf("error: %s\n", err); return 1; }
    CHECK(s->nmesh == 3);
    CHECK(s->nimage == 1);
    // The quad sits under a node moved by (10,0,0) and a child scaled by 2 and moved by (0,5,0):
    // vertex (1,1,0) -> (2,2,0)*... = (2+0+10, 2+5, 0) = (12, 7, 0).
    SceneMesh *q = &s->meshes[0];
    CHECK(q->nvert == 4 && q->nidx == 6);
    CHECK(near_(q->pos[0], 10) && near_(q->pos[1], 5) && near_(q->pos[2], 0));
    CHECK(near_(q->pos[6], 12) && near_(q->pos[7], 7));
    CHECK(near_(q->uv[2], 1) && near_(q->uv[3], 1));
    CHECK(q->idx[0] == 0 && q->idx[4] == 2 && q->idx[5] == 3);
    CHECK(q->image == 0);
    // The triangle has no indices, no uv and a colour factor.
    SceneMesh *t = &s->meshes[1];
    CHECK(t->nidx == 3 && t->idx[2] == 2 && t->image == -1);
    CHECK(near_(t->color[0], 0.5f) && near_(t->color[2], 1));
    CHECK(near_(t->pos[4], 1));
    // Third mesh: byte indices 2,1,0 over positions at byteStride 16: vertices
    // (0,0,0), (2,0,0), (0,2,0). Read packed (12 bytes apiece) the second
    // would come out (0,2,0), so this fails if the stride is ignored.
    SceneMesh *b = &s->meshes[2];
    CHECK(b->nvert == 3 && b->nidx == 3);
    CHECK(b->idx[0] == 2 && b->idx[1] == 1 && b->idx[2] == 0);
    CHECK(near_(b->pos[0], 0) && near_(b->pos[1], 0));      // vertex 0 at (0,0,0)
    CHECK(near_(b->pos[3], 2) && near_(b->pos[4], 0));
    CHECK(near_(b->pos[6], 0) && near_(b->pos[7], 2));
    KtxInfo k;
    CHECK(ktx_parse(s->images[0].bytes, s->images[0].size, &k));
    CHECK(k.glInternalFormat == 0x93B4 && k.width == 6 && k.height == 6 && k.levels == 1);
    CHECK(k.levelSize[0] == 16);
    CHECK(!ktx_parse(s->images[0].bytes, 20, &k));
    scene_free(s);
    // Errors say what is wrong and do not crash.
    CHECK(scene_load_file("/nonexistent", err, sizeof err) == NULL);
    CHECK(scene_load_file(argv[2], err, sizeof err) == NULL);   // not a zip
    printf(failures ? "FAILED\n" : "scene_test: all passed\n");
    return failures != 0;
}
