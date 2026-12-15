// Betta's own dome: a gradient sky with slowly twinkling stars, a glow at the
// horizon and a floor disc with soft rings. All of it is made by the shader
// from the direction or position it draws; there are no image files.
#include "env.h"

#include <GLES3/gl3.h>
#include <math.h>
#include <stdlib.h>
#include <time.h>

#define SLICES 32
#define STACKS 16
#define SKY_RADIUS 50.0f
#define FLOOR_RADIUS 8.0f
#define FLOOR_SEGMENTS 48

struct Env {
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
    glDeleteBuffers(1, &e->vbo);
    glDeleteBuffers(1, &e->ibo);
    glDeleteVertexArrays(1, &e->vao);
    glDeleteProgram(e->program);
    free(e);
}
