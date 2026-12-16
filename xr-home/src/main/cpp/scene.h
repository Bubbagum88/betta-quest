// Reads a home's scene file (spec 48) into plain arrays: no GL here, so it
// is tested on a PC (xr-home/test/run.sh). env.c uploads the result.
#ifndef BETTA_SCENE_H
#define BETTA_SCENE_H

#include <stddef.h>
#include <stdint.h>

typedef struct {
    float *pos;          // 3 floats a vertex, already moved by the node's transform
    float *uv;           // 2 floats a vertex (zeros when the model has none)
    uint32_t *idx;
    uint32_t nvert, nidx;
    int image;           // index into Scene.images, -1 for a plain colour
    float color[4];      // the material's base colour factor
} SceneMesh;

typedef struct {
    uint8_t *bytes;      // the .ktx file, as stored in the scene
    size_t size;
} SceneImage;

typedef struct {
    SceneMesh *meshes;
    uint32_t nmesh;
    SceneImage *images;
    uint32_t nimage;
} Scene;

/** One level of a KTX 1 file: where its bytes are. */
typedef struct {
    uint32_t glInternalFormat, width, height, levels;
    size_t levelOffset[16], levelSize[16];
} KtxInfo;

/**
 * Loads the file at path: a scene.zip holding _WORLD_MODEL.gltf.ovrscene
 * (which holds one .gltf, its .bin and its .ktx files). Null on any error;
 * the reason is in err (when not null).
 */
Scene *scene_load_file(const char *path, char *err, size_t errSize);
void scene_free(Scene *s);

/** Reads a KTX 1 header; false when it is not a KTX 1 file or is cut short. */
int ktx_parse(const uint8_t *bytes, size_t size, KtxInfo *out);

#endif
