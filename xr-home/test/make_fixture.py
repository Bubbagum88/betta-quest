"""Builds a tiny home (spec 48 layout) for scene_test.c: one textured quad on a
node that is moved and scaled, plus a plain triangle. Our own made-up data."""
import json, struct, sys, zipfile

def ktx(w, h):
    magic = bytes([0xAB, 0x4B, 0x54, 0x58, 0x20, 0x31, 0x31, 0xBB, 0x0D, 0x0A, 0x1A, 0x0A])
    level = bytes(range(16))                       # one 6x6 ASTC block is 16 bytes
    head = struct.pack("<13I", 0x04030201, 0, 1, 0x1908, 0x93B4, 0x1908, w, h, 0, 0, 1, 1, 0)
    return magic + head + struct.pack("<I", len(level)) + level

pos = struct.pack("<12f", 0, 0, 0, 1, 0, 0, 1, 1, 0, 0, 1, 0)           # quad
uv = struct.pack("<8f", 0, 1, 1, 1, 1, 0, 0, 0)
idx = struct.pack("<6H", 0, 1, 2, 0, 2, 3)
tri = struct.pack("<9f", 0, 0, 0, 0, 1, 0, 1, 0, 0)
# A third mesh the way stock accepts it: UNSIGNED_BYTE indices (5121) and
# positions interleaved at byteStride 16 (stock allows up to 255).
inter = struct.pack("<4f4f4f", 0, 0, 0, 0, 2, 0, 0, 0, 0, 2, 0, 0)
bidx = bytes([2, 1, 0, 0])                       # three used, one pad byte
buf = pos + uv + idx + tri + inter + bidx
gltf = {
    "asset": {"version": "2.0"},
    "scene": 0, "scenes": [{"nodes": [0, 2, 3]}],
    "nodes": [{"children": [1], "translation": [10, 0, 0]},
              {"mesh": 0, "scale": [2, 2, 2], "translation": [0, 5, 0]},
              {"mesh": 1},
              {"mesh": 2}],
    "meshes": [{"primitives": [{"attributes": {"POSITION": 0, "TEXCOORD_0": 1}, "indices": 2, "material": 0}]},
               {"primitives": [{"attributes": {"POSITION": 3}, "material": 1}]},
               {"primitives": [{"attributes": {"POSITION": 4}, "indices": 5, "material": 1}]}],
    "materials": [{"pbrMetallicRoughness": {"baseColorTexture": {"index": 0}}},
                  {"pbrMetallicRoughness": {"baseColorFactor": [0.5, 0.25, 1, 1]}}],
    "textures": [{"source": 0}], "images": [{"uri": "sky.ktx"}],
    "buffers": [{"uri": "buffer.bin", "byteLength": len(buf)}],
    "bufferViews": [{"buffer": 0, "byteOffset": 0, "byteLength": 48},
                    {"buffer": 0, "byteOffset": 48, "byteLength": 32},
                    {"buffer": 0, "byteOffset": 80, "byteLength": 12},
                    {"buffer": 0, "byteOffset": 92, "byteLength": 36},
                    {"buffer": 0, "byteOffset": 128, "byteLength": 48, "byteStride": 16},
                    {"buffer": 0, "byteOffset": 176, "byteLength": 4}],
    "accessors": [{"bufferView": 0, "componentType": 5126, "count": 4, "type": "VEC3"},
                  {"bufferView": 1, "componentType": 5126, "count": 4, "type": "VEC2"},
                  {"bufferView": 2, "componentType": 5123, "count": 6, "type": "SCALAR"},
                  {"bufferView": 3, "componentType": 5126, "count": 3, "type": "VEC3"},
                  {"bufferView": 4, "componentType": 5126, "count": 3, "type": "VEC3"},
                  {"bufferView": 5, "componentType": 5121, "count": 3, "type": "SCALAR"}],
}
out = sys.argv[1]
with zipfile.ZipFile(out + ".world", "w", zipfile.ZIP_STORED) as z:
    z.writestr("models.gltf", json.dumps(gltf), zipfile.ZIP_DEFLATED)
    z.writestr("buffer.bin", buf)
    z.writestr("sky.ktx", ktx(6, 6))
with zipfile.ZipFile(out, "w", zipfile.ZIP_STORED) as z:
    z.write(out + ".world", "_WORLD_MODEL.gltf.ovrscene")
    z.writestr("_BACKGROUND_LOOP.ogg", b"OggS")
