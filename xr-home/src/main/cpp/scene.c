#include "scene.h"

#include <math.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <zlib.h>

#define MAX_VERTS (4u * 1024 * 1024)

static void fail(char *err, size_t n, const char *msg) {
    if (err && n) snprintf(err, n, "%s", msg);
}

// ---- files and zips -------------------------------------------------------

typedef struct { uint8_t *data; size_t size; int owned; } Blob;

static Blob read_file(const char *path) {
    Blob b = {0};
    FILE *f = fopen(path, "rb");
    if (!f) return b;
    fseek(f, 0, SEEK_END);
    long n = ftell(f);
    fseek(f, 0, SEEK_SET);
    if (n > 0 && (b.data = malloc((size_t)n))) {
        if (fread(b.data, 1, (size_t)n, f) == (size_t)n) { b.size = (size_t)n; b.owned = 1; }
        else { free(b.data); b.data = NULL; }
    }
    fclose(f);
    return b;
}

static uint32_t u16(const uint8_t *p) { return (uint32_t)p[0] | (uint32_t)p[1] << 8; }
static uint32_t u32(const uint8_t *p) { return u16(p) | u16(p + 2) << 16; }

/** Pulls one entry out of a zip held in memory (stored or deflated). */
static Blob zip_entry(const Blob *zip, const char *name, int (*match)(const char *, const char *)) {
    Blob none = {0};
    if (zip->size < 22) return none;
    size_t eocd = 0;
    int found = 0;
    for (size_t i = zip->size - 22;; i--) {
        if (u32(zip->data + i) == 0x06054b50) { eocd = i; found = 1; break; }
        if (i == 0 || zip->size - 22 - i >= 65535) break;
    }
    if (!found) return none;
    uint32_t count = u16(zip->data + eocd + 10);
    size_t at = u32(zip->data + eocd + 16);
    for (uint32_t k = 0; k < count; k++) {
        if (at + 46 > zip->size || u32(zip->data + at) != 0x02014b50) return none;
        const uint8_t *c = zip->data + at;
        uint32_t method = u16(c + 10), csize = u32(c + 20), usize = u32(c + 24);
        uint32_t nlen = u16(c + 28), xlen = u16(c + 30), clen = u16(c + 32), off = u32(c + 42);
        if (at + 46 + nlen > zip->size) return none;
        char fname[256];
        size_t cn = nlen < sizeof fname - 1 ? nlen : sizeof fname - 1;
        memcpy(fname, c + 46, cn);
        fname[cn] = 0;
        at += 46 + nlen + xlen + clen;
        if (!match(fname, name)) continue;
        if ((size_t)off + 30 > zip->size) return none;
        const uint8_t *l = zip->data + off;
        if (u32(l) != 0x04034b50) return none;
        size_t start = (size_t)off + 30 + u16(l + 26) + u16(l + 28);
        if (start + csize > zip->size) return none;
        Blob out = {0};
        if (method == 0) {
            out.data = malloc(csize ? csize : 1);
            if (!out.data) return none;
            memcpy(out.data, zip->data + start, csize);
            out.size = csize;
        } else if (method == 8) {
            out.data = malloc(usize ? usize : 1);
            if (!out.data) return none;
            z_stream z;
            memset(&z, 0, sizeof z);
            if (inflateInit2(&z, -MAX_WBITS) != Z_OK) { free(out.data); return none; }
            z.next_in = (Bytef *)(zip->data + start);
            z.avail_in = csize;
            z.next_out = out.data;
            z.avail_out = usize;
            int r = inflate(&z, Z_FINISH);
            inflateEnd(&z);
            if (r != Z_STREAM_END) { free(out.data); return none; }
            out.size = usize;
        } else {
            return none;
        }
        out.owned = 1;
        return out;
    }
    return none;
}

static int match_exact(const char *entry, const char *want) { return strcmp(entry, want) == 0; }
static int match_suffix(const char *entry, const char *want) {
    size_t a = strlen(entry), b = strlen(want);
    return a >= b && strcmp(entry + a - b, want) == 0;
}

// ---- JSON -----------------------------------------------------------------

typedef enum { J_NULL, J_NUM, J_STR, J_ARR, J_OBJ, J_BOOL } JType;
typedef struct JNode {
    JType type;
    double num;
    char *str;                 // strings, and an object's keys in keys[]
    struct JNode *kids;        // arrays: items; objects: values
    char **keys;
    uint32_t n;
} JNode;

typedef struct { const char *p, *end; int bad; } JCur;

static void ws(JCur *c) { while (c->p < c->end && (*c->p == ' ' || *c->p == '\n' || *c->p == '\t' || *c->p == '\r')) c->p++; }

static char *jstring(JCur *c) {
    if (c->p >= c->end || *c->p != '"') { c->bad = 1; return NULL; }
    c->p++;
    const char *s = c->p;
    size_t cap = 0;
    while (c->p < c->end && *c->p != '"') { if (*c->p == '\\') c->p++; c->p++; cap++; }
    if (c->p >= c->end) { c->bad = 1; return NULL; }
    char *out = malloc(cap + 1);
    if (!out) { c->bad = 1; return NULL; }
    size_t o = 0;
    for (const char *q = s; q < c->p && o < cap; q++) {
        if (*q == '\\' && q + 1 < c->p) {
            q++;
            out[o++] = *q == 'n' ? '\n' : *q == 't' ? '\t' : *q;   // \uXXXX is not needed by glTF names we read
        } else {
            out[o++] = *q;
        }
    }
    out[o] = 0;
    c->p++;
    return out;
}

static void jparse(JCur *c, JNode *out, int depth) {
    memset(out, 0, sizeof *out);
    ws(c);
    if (c->bad || c->p >= c->end || depth > 64) { c->bad = 1; return; }
    char ch = *c->p;
    if (ch == '"') { out->type = J_STR; out->str = jstring(c); return; }
    if (ch == '[' || ch == '{') {
        int obj = ch == '{';
        out->type = obj ? J_OBJ : J_ARR;
        c->p++;
        uint32_t cap = 0;
        for (;;) {
            ws(c);
            if (c->p >= c->end) { c->bad = 1; return; }
            if (*c->p == (obj ? '}' : ']')) { c->p++; return; }
            if (out->n) {
                if (*c->p != ',') { c->bad = 1; return; }
                c->p++;
                ws(c);
            }
            if (out->n == cap) {
                cap = cap ? cap * 2 : 8;
                JNode *k = realloc(out->kids, cap * sizeof *k);
                char **ks = obj ? realloc(out->keys, cap * sizeof *ks) : NULL;
                if (!k || (obj && !ks)) { c->bad = 1; return; }
                out->kids = k;
                if (obj) out->keys = ks;
            }
            if (obj) {
                char *key = jstring(c);
                if (!key) return;
                ws(c);
                if (c->p >= c->end || *c->p != ':') { free(key); c->bad = 1; return; }
                c->p++;
                out->keys[out->n] = key;
            }
            jparse(c, &out->kids[out->n], depth + 1);
            out->n++;
            if (c->bad) return;
        }
    }
    if (!strncmp(c->p, "true", 4)) { c->p += 4; out->type = J_BOOL; out->num = 1; return; }
    if (!strncmp(c->p, "false", 5)) { c->p += 5; out->type = J_BOOL; return; }
    if (!strncmp(c->p, "null", 4)) { c->p += 4; return; }
    char *endp;
    out->num = strtod(c->p, &endp);
    if (endp == c->p) { c->bad = 1; return; }
    c->p = endp;
    out->type = J_NUM;
}

static void jfree(JNode *n) {
    for (uint32_t i = 0; i < n->n; i++) {
        jfree(&n->kids[i]);
        if (n->keys) free(n->keys[i]);
    }
    free(n->kids);
    free(n->keys);
    free(n->str);
}

static const JNode *jget(const JNode *o, const char *key) {
    if (!o || o->type != J_OBJ) return NULL;
    for (uint32_t i = 0; i < o->n; i++) if (!strcmp(o->keys[i], key)) return &o->kids[i];
    return NULL;
}
static const JNode *jat(const JNode *a, uint32_t i) { return a && a->type == J_ARR && i < a->n ? &a->kids[i] : NULL; }
static double jnum(const JNode *n, double def) { return n && (n->type == J_NUM || n->type == J_BOOL) ? n->num : def; }

// ---- 4x4 matrices (column-major) ---------------------------------------------

static void mmul(float *o, const float *a, const float *b) {
    float r[16];
    for (int c = 0; c < 4; c++)
        for (int row = 0; row < 4; row++) {
            float s = 0;
            for (int k = 0; k < 4; k++) s += a[k * 4 + row] * b[c * 4 + k];
            r[c * 4 + row] = s;
        }
    memcpy(o, r, sizeof r);
}

static void node_matrix(const JNode *node, float *m) {
    const JNode *mat = jget(node, "matrix");
    if (mat && mat->type == J_ARR && mat->n == 16) {
        for (int i = 0; i < 16; i++) m[i] = (float)jnum(&mat->kids[i], 0);
        return;
    }
    float t[3] = {0, 0, 0}, q[4] = {0, 0, 0, 1}, s[3] = {1, 1, 1};
    const JNode *a;
    if ((a = jget(node, "translation")) && a->n == 3) for (int i = 0; i < 3; i++) t[i] = (float)jnum(&a->kids[i], 0);
    if ((a = jget(node, "rotation")) && a->n == 4) for (int i = 0; i < 4; i++) q[i] = (float)jnum(&a->kids[i], i == 3);
    if ((a = jget(node, "scale")) && a->n == 3) for (int i = 0; i < 3; i++) s[i] = (float)jnum(&a->kids[i], 1);
    float x = q[0], y = q[1], z = q[2], w = q[3];
    memset(m, 0, 16 * sizeof *m);
    m[0] = (1 - 2 * (y * y + z * z)) * s[0]; m[1] = 2 * (x * y + w * z) * s[0]; m[2] = 2 * (x * z - w * y) * s[0];
    m[4] = 2 * (x * y - w * z) * s[1]; m[5] = (1 - 2 * (x * x + z * z)) * s[1]; m[6] = 2 * (y * z + w * x) * s[1];
    m[8] = 2 * (x * z + w * y) * s[2]; m[9] = 2 * (y * z - w * x) * s[2]; m[10] = (1 - 2 * (x * x + y * y)) * s[2];
    m[12] = t[0]; m[13] = t[1]; m[14] = t[2]; m[15] = 1;
}

// ---- glTF -----------------------------------------------------------------

typedef struct {
    const JNode *root;
    const Blob *bin;
    Scene *scene;
    uint32_t cap;
    char *err;
    size_t errSize;
    int ok;
} Ctx;

/** Where an accessor's elements are in the buffer; false for anything we do not read. */
static int accessor(const Ctx *x, int index, const uint8_t **data, size_t *stride, uint32_t *count,
                    uint32_t *ctype, uint32_t *ncomp) {
    const JNode *acc = jat(jget(x->root, "accessors"), (uint32_t)index);
    const JNode *bv = acc ? jat(jget(x->root, "bufferViews"), (uint32_t)jnum(jget(acc, "bufferView"), -1)) : NULL;
    if (!acc || !bv || jnum(jget(bv, "buffer"), 0) != 0) return 0;
    const char *type = jget(acc, "type") ? jget(acc, "type")->str : NULL;
    if (!type) return 0;
    *ncomp = !strcmp(type, "SCALAR") ? 1 : !strcmp(type, "VEC2") ? 2 : !strcmp(type, "VEC3") ? 3 : 4;
    *ctype = (uint32_t)jnum(jget(acc, "componentType"), 0);
    uint32_t csize = *ctype == 5126 || *ctype == 5125 ? 4 : *ctype == 5123 ? 2 : *ctype == 5121 ? 1 : 0;
    if (!csize) return 0;
    *count = (uint32_t)jnum(jget(acc, "count"), 0);
    size_t off = (size_t)jnum(jget(bv, "byteOffset"), 0) + (size_t)jnum(jget(acc, "byteOffset"), 0);
    *stride = (size_t)jnum(jget(bv, "byteStride"), 0);
    if (!*stride) *stride = csize * *ncomp;
    if (*count && off + (*count - 1) * *stride + csize * *ncomp > x->bin->size) return 0;
    *data = x->bin->data + off;
    return 1;
}

static float rdf(const uint8_t *p) { float f; memcpy(&f, p, 4); return f; }

static void add_primitive(Ctx *x, const JNode *prim, const float *m) {
    if (!x->ok) return;
    if (jnum(jget(prim, "mode"), 4) != 4) return;                 // triangles only (spec 48)
    const JNode *attrs = jget(prim, "attributes");
    const uint8_t *pd, *ud = NULL, *id = NULL;
    size_t ps, us = 0, is;
    uint32_t pc, uc = 0, ic, pt, ut = 0, it, pn, un = 0, in;
    if (!accessor(x, (int)jnum(jget(attrs, "POSITION"), -1), &pd, &ps, &pc, &pt, &pn) || pt != 5126 || pn != 3) {
        fail(x->err, x->errSize, "a mesh has no float POSITION"); x->ok = 0; return;
    }
    if (pc > MAX_VERTS) { fail(x->err, x->errSize, "a mesh is too big"); x->ok = 0; return; }
    int hasUv = accessor(x, (int)jnum(jget(attrs, "TEXCOORD_0"), -1), &ud, &us, &uc, &ut, &un)
                && ut == 5126 && un == 2 && uc == pc;
    uint32_t nidx = pc;
    int hasIdx = accessor(x, (int)jnum(jget(prim, "indices"), -1), &id, &is, &ic, &it, &in) && in == 1;
    if (hasIdx) nidx = ic;
    if (nidx % 3) { fail(x->err, x->errSize, "a mesh is not whole triangles"); x->ok = 0; return; }

    if (x->scene->nmesh == x->cap) {
        x->cap = x->cap ? x->cap * 2 : 32;
        SceneMesh *g = realloc(x->scene->meshes, x->cap * sizeof *g);
        if (!g) { x->ok = 0; return; }
        x->scene->meshes = g;
    }
    SceneMesh *mesh = &x->scene->meshes[x->scene->nmesh];
    memset(mesh, 0, sizeof *mesh);
    mesh->nvert = pc;
    mesh->nidx = nidx;
    mesh->image = -1;
    mesh->color[0] = mesh->color[1] = mesh->color[2] = mesh->color[3] = 1;
    mesh->pos = malloc(sizeof(float) * 3 * (pc ? pc : 1));
    mesh->uv = calloc(2 * (pc ? pc : 1), sizeof(float));
    mesh->idx = malloc(sizeof(uint32_t) * (nidx ? nidx : 1));
    if (!mesh->pos || !mesh->uv || !mesh->idx) {
        free(mesh->pos); free(mesh->uv); free(mesh->idx); x->ok = 0; return;
    }
    for (uint32_t i = 0; i < pc; i++) {
        float v[3] = {rdf(pd + i * ps), rdf(pd + i * ps + 4), rdf(pd + i * ps + 8)};
        for (int r = 0; r < 3; r++) mesh->pos[i * 3 + r] = m[r] * v[0] + m[4 + r] * v[1] + m[8 + r] * v[2] + m[12 + r];
        if (hasUv) { mesh->uv[i * 2] = rdf(ud + i * us); mesh->uv[i * 2 + 1] = rdf(ud + i * us + 4); }
    }
    for (uint32_t i = 0; i < nidx; i++) {
        uint32_t v = i;
        if (hasIdx) {
            const uint8_t *p = id + i * is;
            v = it == 5125 ? u32(p) : it == 5123 ? u16(p) : p[0];
        }
        if (v >= pc) { free(mesh->pos); free(mesh->uv); free(mesh->idx);
                       fail(x->err, x->errSize, "an index is out of range"); x->ok = 0; return; }
        mesh->idx[i] = v;
    }
    // Material: base colour factor and texture.
    const JNode *mat = jat(jget(x->root, "materials"), (uint32_t)jnum(jget(prim, "material"), -1));
    const JNode *pbr = jget(mat, "pbrMetallicRoughness");
    const JNode *f = jget(pbr, "baseColorFactor");
    if (f && f->n == 4) for (int i = 0; i < 4; i++) mesh->color[i] = (float)jnum(&f->kids[i], 1);
    const JNode *bt = jget(pbr, "baseColorTexture");
    const JNode *tex = bt ? jat(jget(x->root, "textures"), (uint32_t)jnum(jget(bt, "index"), -1)) : NULL;
    int src = tex ? (int)jnum(jget(tex, "source"), -1) : -1;
    if (src >= 0 && (uint32_t)src < x->scene->nimage) mesh->image = src;
    x->scene->nmesh++;
}

static void walk(Ctx *x, uint32_t nodeIndex, const float *parent, int depth) {
    const JNode *node = jat(jget(x->root, "nodes"), nodeIndex);
    if (!node || depth > 64 || !x->ok) return;
    float local[16], m[16];
    node_matrix(node, local);
    mmul(m, parent, local);
    const JNode *mesh = jat(jget(x->root, "meshes"), (uint32_t)jnum(jget(node, "mesh"), -1));
    const JNode *prims = jget(mesh, "primitives");
    for (uint32_t i = 0; prims && i < prims->n; i++) add_primitive(x, &prims->kids[i], m);
    const JNode *kids = jget(node, "children");
    for (uint32_t i = 0; kids && i < kids->n; i++) walk(x, (uint32_t)jnum(&kids->kids[i], -1), m, depth + 1);
}

void scene_free(Scene *s) {
    if (!s) return;
    for (uint32_t i = 0; i < s->nmesh; i++) { free(s->meshes[i].pos); free(s->meshes[i].uv); free(s->meshes[i].idx); }
    for (uint32_t i = 0; i < s->nimage; i++) free(s->images[i].bytes);
    free(s->meshes);
    free(s->images);
    free(s);
}

Scene *scene_load_file(const char *path, char *err, size_t errSize) {
    Scene *scene = NULL;
    Blob outer = read_file(path), world = {0}, gltf = {0}, bin = {0};
    JNode root;
    int parsed = 0;
    if (!outer.data) { fail(err, errSize, "cannot read the scene file"); return NULL; }
    world = zip_entry(&outer, "_WORLD_MODEL.gltf.ovrscene", match_exact);
    if (!world.data) { fail(err, errSize, "no _WORLD_MODEL.gltf.ovrscene in the scene"); goto done; }
    gltf = zip_entry(&world, ".gltf", match_suffix);
    if (!gltf.data) { fail(err, errSize, "no .gltf in the world model"); goto done; }
    JCur cur = {(const char *)gltf.data, (const char *)gltf.data + gltf.size, 0};
    jparse(&cur, &root, 0);
    parsed = 1;
    if (cur.bad || root.type != J_OBJ) { fail(err, errSize, "the .gltf is not valid JSON"); goto done; }
    const JNode *asset = jget(&root, "asset");
    if (!jget(asset, "version") || !jget(asset, "version")->str || strcmp(jget(asset, "version")->str, "2.0")) {
        fail(err, errSize, "not glTF 2.0"); goto done;
    }
    const JNode *bufs = jget(&root, "buffers");
    const JNode *uri = jget(jat(bufs, 0), "uri");
    if (!uri || !uri->str) { fail(err, errSize, "the buffer is not a file in the scene"); goto done; }
    bin = zip_entry(&world, uri->str, match_exact);
    if (!bin.data) { fail(err, errSize, "the buffer file is missing"); goto done; }

    scene = calloc(1, sizeof *scene);
    if (!scene) goto done;
    const JNode *imgs = jget(&root, "images");
    uint32_t ni = imgs ? imgs->n : 0;
    scene->images = calloc(ni ? ni : 1, sizeof *scene->images);
    if (!scene->images) { scene_free(scene); scene = NULL; goto done; }
    scene->nimage = ni;
    for (uint32_t i = 0; i < ni; i++) {          // a missing picture leaves that mesh plain-coloured
        const JNode *u = jget(&imgs->kids[i], "uri");
        if (!u || !u->str) continue;
        Blob b = zip_entry(&world, u->str, match_exact);
        scene->images[i].bytes = b.data;
        scene->images[i].size = b.size;
    }
    Ctx x = {&root, &bin, scene, 0, err, errSize, 1};
    float id[16] = {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1};
    const JNode *scenes = jget(&root, "scenes");
    const JNode *sc = jat(scenes, (uint32_t)jnum(jget(&root, "scene"), 0));
    const JNode *roots = jget(sc, "nodes");
    for (uint32_t i = 0; roots && i < roots->n; i++) walk(&x, (uint32_t)jnum(&roots->kids[i], -1), id, 0);
    if (!x.ok || scene->nmesh == 0) {
        if (x.ok) fail(err, errSize, "the scene holds no triangles");
        scene_free(scene);
        scene = NULL;
    }
done:
    if (parsed) jfree(&root);
    free(outer.data); free(world.data); free(gltf.data); free(bin.data);
    return scene;
}

// ---- KTX 1 ----------------------------------------------------------------

int ktx_parse(const uint8_t *b, size_t size, KtxInfo *out) {
    static const uint8_t magic[12] = {0xAB, 0x4B, 0x54, 0x58, 0x20, 0x31, 0x31, 0xBB, 0x0D, 0x0A, 0x1A, 0x0A};
    if (size < 64 || memcmp(b, magic, 12)) return 0;
    if (u32(b + 12) != 0x04030201) return 0;                      // little-endian files only
    memset(out, 0, sizeof *out);
    out->glInternalFormat = u32(b + 28);
    out->width = u32(b + 36);
    out->height = u32(b + 40);
    uint32_t levels = u32(b + 56), kv = u32(b + 60);
    if (!levels) levels = 1;
    if (levels > 16 || u32(b + 52) > 1 || u32(b + 48) > 1) return 0;   // one face, no arrays
    size_t at = 64 + (size_t)kv;
    for (uint32_t i = 0; i < levels; i++) {
        if (at + 4 > size) return 0;
        size_t n = u32(b + at);
        at += 4;
        if (at + n > size) return 0;
        out->levelOffset[i] = at;
        out->levelSize[i] = n;
        at += (n + 3) & ~(size_t)3;
    }
    out->levels = levels;
    return 1;
}
