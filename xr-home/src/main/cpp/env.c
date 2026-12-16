// Betta's own dome: a gradient sky with slowly twinkling stars, a glow at the
// horizon and a floor disc with soft rings. All of it is made by the shader
// from the direction or position it draws; there are no image files.
#include "env.h"
#include "scene.h"

#include <android/log.h>
#include <GLES3/gl3.h>
#include <string.h>
#include <math.h>
#include <stdio.h>
#include <stdlib.h>
#include <time.h>

#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, "BettaHome", __VA_ARGS__)
#define SLICES 32
#define STACKS 16
#define SKY_RADIUS 50.0f
#define FLOOR_RADIUS 8.0f
#define FLOOR_SEGMENTS 48

typedef struct {
    GLuint vao, vbo, ibo, texture;   // texture 0: a plain colour
    GLsizei indices;
    float color[4];
} GlMesh;

struct Env {
    GLuint sceneProgram;
    GLint sceneMvp, sceneColor, sceneTextured;
    GlMesh *meshes;
    unsigned nmesh;
    GLuint program, vao, vbo, ibo;
    GLsizei skyIndices, floorFirst, floorCount;
    GLint mvpLoc, modeLoc, timeLoc, floorLoc;
};

static const char *kVs =
    "#version 300 es\n"
    "uniform mat4 mvp;\n"
    "layout(location=0) in vec3 pos;\n"
    "out vec3 p;\n"
    "void main(){ p = pos; gl_Position = mvp * vec4(pos, 1.0); }\n";

// mode 0: the sky (p is on a sphere round the eye); mode 1: the floor (p is
// in metres, floor at y 0).
static const char *kFs =
    "#version 300 es\n"
    "precision highp float;\n"
    "uniform int mode;\n"
    "uniform float time;\n"
    "in vec3 p; out vec4 o;\n"
    "float hash(vec3 c){ return fract(sin(dot(c, vec3(12.9898, 78.233, 37.719))) * 43758.5453); }\n"
    "void main(){\n"
    "  if (mode == 0) {\n"
    "    vec3 d = normalize(p);\n"
    "    float up = clamp(d.y, -1.0, 1.0);\n"
    "    vec3 zenith = vec3(0.015, 0.02, 0.07), horizon = vec3(0.07, 0.17, 0.26);\n"
    "    vec3 c = mix(horizon, zenith, pow(clamp(up, 0.0, 1.0), 0.55));\n"
    "    c += vec3(0.10, 0.22, 0.26) * exp(-abs(up) * 9.0);\n"        // the horizon glow
    "    c = mix(c, vec3(0.01, 0.015, 0.03), (1.0 - smoothstep(-0.35, 0.0, up)));\n"  // below the floor
    "    vec3 g = floor(d * 90.0);\n"
    "    float s = step(0.9965, hash(g));\n"
    "    float tw = 0.65 + 0.35 * sin(time * 1.7 + hash(g + 3.0) * 40.0);\n"
    "    c += vec3(0.9, 0.95, 1.0) * s * tw * smoothstep(0.02, 0.3, up);\n"
    "    o = vec4(c, 1.0);\n"
    "  } else {\n"
    "    float r = length(p.xz);\n"
    "    float ring = smoothstep(0.94, 1.0, abs(fract(r * 0.5) - 0.5) * 2.0);\n"
    "    vec3 base = vec3(0.025, 0.045, 0.075);\n"
    "    vec3 c = base + vec3(0.05, 0.13, 0.2) * ring * (1.0 - r / 8.0);\n"
    "    c += vec3(0.05, 0.12, 0.18) * exp(-r * 0.55);\n"            // a soft pool under the user
    "    float a = (1.0 - smoothstep(5.0, 8.0, r));\n"                       // fades into the sky
    "    o = vec4(c, a);\n"
    "  }\n"
    "}\n";

static const char *kSceneVs =
    "#version 300 es\n"
    "uniform mat4 mvp;\n"
    "layout(location=0) in vec3 pos;\n"
    "layout(location=1) in vec2 uv;\n"
    "out vec2 t;\n"
    "void main(){ t = uv; gl_Position = mvp * vec4(pos, 1.0); }\n";
static const char *kSceneFs =
    "#version 300 es\n"
    "precision mediump float;\n"
    "uniform sampler2D tex;\n"
    "uniform vec4 color;\n"
    "uniform int textured;\n"
    "in vec2 t; out vec4 o;\n"
    "void main(){ o = textured != 0 ? texture(tex, t) * vec4(color.rgb, 1.0) : vec4(color.rgb, 1.0); }\n";

static double now_ms(void) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return ts.tv_sec * 1000.0 + ts.tv_nsec / 1e6;
}

/** What one headset pass needs to answer: how big, where, and how long (docs/HOMES.md). */
static void log_scene(const Scene *s, double readMs) {
    float lo[3] = {1e30f, 1e30f, 1e30f}, hi[3] = {-1e30f, -1e30f, -1e30f};
    uint64_t verts = 0, tris = 0;
    for (uint32_t i = 0; i < s->nmesh; i++) {
        const SceneMesh *m = &s->meshes[i];
        verts += m->nvert;
        tris += m->nidx / 3;
        for (uint32_t j = 0; j < m->nvert; j++)
            for (int k = 0; k < 3; k++) {
                float v = m->pos[j * 3 + k];
                if (v < lo[k]) lo[k] = v;
                if (v > hi[k]) hi[k] = v;
            }
    }
    LOGI("home scene read: %u meshes, %llu vertices, %llu triangles, %u pictures, %.0f ms",
         s->nmesh, (unsigned long long)verts, (unsigned long long)tris, s->nimage, readMs);
    LOGI("home scene bounds (metres): x %.2f..%.2f  y %.2f..%.2f  z %.2f..%.2f  (floor is drawn at y 0 = the stage floor)",
         lo[0], hi[0], lo[1], hi[1], lo[2], hi[2]);
}

static void scene_clear(Env *e);
static void draw_scene(Env *e, const float *worldMvp, float floorY);

static GLuint compile(GLenum type, const char *src) {
    GLuint s = glCreateShader(type);
    glShaderSource(s, 1, &src, NULL);
    glCompileShader(s);
    GLint ok = 0;
    glGetShaderiv(s, GL_COMPILE_STATUS, &ok);
    if (!ok) { glDeleteShader(s); return 0; }
    return s;
}

Env *env_create(void) {
    Env *e = calloc(1, sizeof *e);
    if (!e) return NULL;
    GLuint vs = compile(GL_VERTEX_SHADER, kVs), fs = compile(GL_FRAGMENT_SHADER, kFs);
    if (!vs || !fs) { free(e); return NULL; }
    e->program = glCreateProgram();
    glAttachShader(e->program, vs);
    glAttachShader(e->program, fs);
    glLinkProgram(e->program);
    glDeleteShader(vs);
    glDeleteShader(fs);
    GLint ok = 0;
    glGetProgramiv(e->program, GL_LINK_STATUS, &ok);
    if (!ok) { glDeleteProgram(e->program); free(e); return NULL; }
    e->mvpLoc = glGetUniformLocation(e->program, "mvp");
    e->modeLoc = glGetUniformLocation(e->program, "mode");
    e->timeLoc = glGetUniformLocation(e->program, "time");

    // Vertices: the sky sphere, then the floor fan (centre + ring).
    int skyVerts = (STACKS + 1) * (SLICES + 1);
    int floorVerts = FLOOR_SEGMENTS + 2;
    float *v = malloc(sizeof(float) * 3 * (size_t)(skyVerts + floorVerts));
    GLushort *idx = malloc(sizeof(GLushort) * (size_t)(STACKS * SLICES * 6));
    if (!v || !idx) { free(v); free(idx); free(e); return NULL; }
    int n = 0;
    for (int i = 0; i <= STACKS; i++) {
        float phi = (float)M_PI * i / STACKS;           // 0 at the top
        for (int j = 0; j <= SLICES; j++) {
            float th = 2.0f * (float)M_PI * j / SLICES;
            v[n++] = SKY_RADIUS * sinf(phi) * cosf(th);
            v[n++] = SKY_RADIUS * cosf(phi);
            v[n++] = SKY_RADIUS * sinf(phi) * sinf(th);
        }
    }
    int k = 0;
    for (int i = 0; i < STACKS; i++) {
        for (int j = 0; j < SLICES; j++) {
            GLushort a = (GLushort)(i * (SLICES + 1) + j), b = (GLushort)(a + SLICES + 1);
            idx[k++] = a; idx[k++] = b; idx[k++] = (GLushort)(a + 1);
            idx[k++] = (GLushort)(a + 1); idx[k++] = b; idx[k++] = (GLushort)(b + 1);
        }
    }
    e->skyIndices = k;
    v[n++] = 0; v[n++] = 0; v[n++] = 0;
    for (int i = 0; i <= FLOOR_SEGMENTS; i++) {
        float th = 2.0f * (float)M_PI * i / FLOOR_SEGMENTS;
        v[n++] = FLOOR_RADIUS * cosf(th);
        v[n++] = 0;
        v[n++] = FLOOR_RADIUS * sinf(th);
    }
    e->floorFirst = skyVerts;
    e->floorCount = floorVerts;

    glGenVertexArrays(1, &e->vao);
    glBindVertexArray(e->vao);
    glGenBuffers(1, &e->vbo);
    glBindBuffer(GL_ARRAY_BUFFER, e->vbo);
    glBufferData(GL_ARRAY_BUFFER, (GLsizeiptr)(sizeof(float) * (size_t)n), v, GL_STATIC_DRAW);
    glGenBuffers(1, &e->ibo);
    glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, e->ibo);
    glBufferData(GL_ELEMENT_ARRAY_BUFFER, (GLsizeiptr)(sizeof(GLushort) * (size_t)k), idx, GL_STATIC_DRAW);
    glEnableVertexAttribArray(0);
    glVertexAttribPointer(0, 3, GL_FLOAT, GL_FALSE, 3 * sizeof(float), (void *)0);
    glBindVertexArray(0);
    free(v);
    free(idx);
    return e;
}

void env_draw(Env *e, const float *skyMvp, const float *worldMvp, float floorY) {
    if (!e) return;
    if (e->nmesh) { draw_scene(e, worldMvp, floorY); return; }
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    float t = (float)(ts.tv_sec % 100000) + (float)ts.tv_nsec * 1e-9f;
    glUseProgram(e->program);
    glBindVertexArray(e->vao);
    glUniform1f(e->timeLoc, t);
    // The sky: the inside of the sphere, whichever way it winds.
    glDisable(GL_CULL_FACE);
    glDisable(GL_BLEND);
    glUniform1i(e->modeLoc, 0);
    glUniformMatrix4fv(e->mvpLoc, 1, GL_FALSE, skyMvp);
    glDrawElements(GL_TRIANGLES, e->skyIndices, GL_UNSIGNED_SHORT, (void *)0);
    // The floor, moved to where the real floor is.
    float m[16];
    for (int i = 0; i < 16; i++) m[i] = worldMvp[i];
    // mvp * translate(0, floorY, 0): column 3 += floorY * column 1.
    for (int r = 0; r < 4; r++) m[12 + r] += floorY * worldMvp[4 + r];
    glEnable(GL_BLEND);
    glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
    glUniform1i(e->modeLoc, 1);
    glUniformMatrix4fv(e->mvpLoc, 1, GL_FALSE, m);
    glDrawArrays(GL_TRIANGLE_FAN, e->floorFirst, e->floorCount);
    glDisable(GL_BLEND);
    glBindVertexArray(0);
}

void env_destroy(Env *e) {
    if (!e) return;
    scene_clear(e);
    if (e->sceneProgram) glDeleteProgram(e->sceneProgram);
    glDeleteBuffers(1, &e->vbo);
    glDeleteBuffers(1, &e->ibo);
    glDeleteVertexArrays(1, &e->vao);
    glDeleteProgram(e->program);
    free(e);
}

// ---- a home from a scene file (spec 48) -----------------------------------

static void scene_clear(Env *e) {
    for (unsigned i = 0; i < e->nmesh; i++) {
        GlMesh *m = &e->meshes[i];
        glDeleteBuffers(1, &m->vbo);
        glDeleteBuffers(1, &m->ibo);
        glDeleteVertexArrays(1, &m->vao);
        if (m->texture) glDeleteTextures(1, &m->texture);
    }
    free(e->meshes);
    e->meshes = NULL;
    e->nmesh = 0;
}

static bool has_astc(void) {
    const char *x = (const char *)glGetString(GL_EXTENSIONS);
    return x && strstr(x, "GL_KHR_texture_compression_astc_ldr");
}

/** Uploads a KTX 1 picture with its mip chain; 0 when the GPU refuses it. */
static GLuint upload_ktx(const SceneImage *img) {
    KtxInfo k;
    if (!img->bytes || !ktx_parse(img->bytes, img->size, &k) || !has_astc()) return 0;
    GLuint t = 0;
    glGenTextures(1, &t);
    glBindTexture(GL_TEXTURE_2D, t);
    while (glGetError() != GL_NO_ERROR) {}
    for (uint32_t l = 0; l < k.levels; l++) {
        uint32_t w = k.width >> l, h = k.height >> l;
        glCompressedTexImage2D(GL_TEXTURE_2D, (GLint)l, k.glInternalFormat, (GLsizei)(w ? w : 1),
                               (GLsizei)(h ? h : 1), 0, (GLsizei)k.levelSize[l], img->bytes + k.levelOffset[l]);
    }
    if (glGetError() != GL_NO_ERROR) { glDeleteTextures(1, &t); return 0; }
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, k.levels > 1 ? GL_LINEAR_MIPMAP_LINEAR : GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_REPEAT);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_REPEAT);
    return t;
}

bool env_set_scene(Env *e, const char *path, char *err, unsigned errSize) {
    if (!e) return false;
    scene_clear(e);
    if (!path) return false;
    double t0 = now_ms();
    Scene *s = scene_load_file(path, err, errSize);
    if (!s) return false;
    double tRead = now_ms();
    log_scene(s, tRead - t0);
    if (!e->sceneProgram) {
        GLuint vs = compile(GL_VERTEX_SHADER, kSceneVs), fs = compile(GL_FRAGMENT_SHADER, kSceneFs);
        if (!vs || !fs) { scene_free(s); if (err && errSize) snprintf(err, errSize, "scene shader"); return false; }
        e->sceneProgram = glCreateProgram();
        glAttachShader(e->sceneProgram, vs);
        glAttachShader(e->sceneProgram, fs);
        glLinkProgram(e->sceneProgram);
        glDeleteShader(vs);
        glDeleteShader(fs);
        e->sceneMvp = glGetUniformLocation(e->sceneProgram, "mvp");
        e->sceneColor = glGetUniformLocation(e->sceneProgram, "color");
        e->sceneTextured = glGetUniformLocation(e->sceneProgram, "textured");
    }
    GLuint *textures = calloc(s->nimage ? s->nimage : 1, sizeof *textures);
    uint8_t *tried = calloc(s->nimage ? s->nimage : 1, 1);
    e->meshes = calloc(s->nmesh, sizeof *e->meshes);
    if (!textures || !tried || !e->meshes) { free(textures); free(tried); scene_clear(e); scene_free(s); return false; }
    for (uint32_t i = 0; i < s->nmesh; i++) {
        SceneMesh *m = &s->meshes[i];
        GlMesh *g = &e->meshes[e->nmesh++];
        float *v = malloc(sizeof(float) * 5 * (m->nvert ? m->nvert : 1));
        if (!v) { e->nmesh--; continue; }
        for (uint32_t j = 0; j < m->nvert; j++) {
            memcpy(v + j * 5, m->pos + j * 3, 3 * sizeof(float));
            memcpy(v + j * 5 + 3, m->uv + j * 2, 2 * sizeof(float));
        }
        glGenVertexArrays(1, &g->vao);
        glBindVertexArray(g->vao);
        glGenBuffers(1, &g->vbo);
        glBindBuffer(GL_ARRAY_BUFFER, g->vbo);
        glBufferData(GL_ARRAY_BUFFER, (GLsizeiptr)(sizeof(float) * 5 * m->nvert), v, GL_STATIC_DRAW);
        glGenBuffers(1, &g->ibo);
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, g->ibo);
        glBufferData(GL_ELEMENT_ARRAY_BUFFER, (GLsizeiptr)(sizeof(uint32_t) * m->nidx), m->idx, GL_STATIC_DRAW);
        glEnableVertexAttribArray(0);
        glVertexAttribPointer(0, 3, GL_FLOAT, GL_FALSE, 5 * sizeof(float), (void *)0);
        glEnableVertexAttribArray(1);
        glVertexAttribPointer(1, 2, GL_FLOAT, GL_FALSE, 5 * sizeof(float), (void *)(3 * sizeof(float)));
        free(v);
        g->indices = (GLsizei)m->nidx;
        memcpy(g->color, m->color, sizeof g->color);
        if (m->image >= 0) {                      // each picture is uploaded once, whoever shares it
            if (!tried[m->image]) { textures[m->image] = upload_ktx(&s->images[m->image]); tried[m->image] = 1; }
            g->texture = textures[m->image];
            if (g->texture) g->color[0] = g->color[1] = g->color[2] = 1;
            else g->color[0] = g->color[1] = g->color[2] = 0.15f;   // picture unusable: a dark stand-in
        }
    }
    glBindVertexArray(0);
    unsigned usable = 0, wanted = 0;
    for (uint32_t i = 0; i < s->nimage; i++) { wanted += tried[i]; usable += tried[i] && textures[i]; }
    LOGI("home scene upload: %u meshes, %u of %u pictures on the GPU (astc extension %s), %.0f ms",
         e->nmesh, usable, wanted, has_astc() ? "yes" : "NO", now_ms() - tRead);
    free(textures);
    free(tried);
    scene_free(s);
    return e->nmesh > 0;
}

static void draw_scene(Env *e, const float *worldMvp, float floorY) {
    float m[16];
    memcpy(m, worldMvp, sizeof m);
    for (int r = 0; r < 4; r++) m[12 + r] += floorY * worldMvp[4 + r];
    glDisable(GL_BLEND);
    glUseProgram(e->sceneProgram);
    glUniformMatrix4fv(e->sceneMvp, 1, GL_FALSE, m);
    glActiveTexture(GL_TEXTURE0);
    for (unsigned i = 0; i < e->nmesh; i++) {
        GlMesh *g = &e->meshes[i];
        glBindVertexArray(g->vao);
        glBindTexture(GL_TEXTURE_2D, g->texture);
        glUniform1i(e->sceneTextured, g->texture != 0);
        glUniform4fv(e->sceneColor, 1, g->color);
        glDrawElements(GL_TRIANGLES, g->indices, GL_UNSIGNED_INT, (void *)0);
    }
    glBindVertexArray(0);
}
