# Homes (the room behind the windows)

Specs: 48 (the environment file), 50 (the home store and how a home is chosen). Clean room: only the
preference keys, meta-data name and package-name prefixes the specs give are used.

## Parts

| Part | Where | Job |
| --- | --- | --- |
| Rules | `core/HomeEnvironments` | Pure Java, tested on a PC. Reads the stored value, decides which home is active (selected, else default), which installed packages count as homes, whether one may be removed, and builds the root commands. Accepts only package names, so no text reaches a shell. |
| Betta's dome | `xr-home/.../cpp/env.c` | The default room, drawn by shaders alone (sky, stars, horizon glow, floor rings). No image files, nothing from Meta. Falls back to the old grid if it fails to build. |
| Chooser | `feature-settings/HomesSection` | Settings > Display > Homes. Lists "Betta dome" and every installed home, applies one, uninstalls one. |

## How a choice is stored

Betta writes Meta's own key, `environment_selected`, through `oculuspreferences` as root, so Meta's Settings
page and Betta Home read the same choice (spec 50 section 8).

- Betta dome: `--reset environment_selected` (the default home applies, or Betta's dome when there is none).
- A home: `--setc environment_selected 'apk://<package>/assets/scene.zip'`.
- Uninstall: if the home is selected, reset first, then `pm uninstall`, in one root command.
  Never offered for the Quest 1 fallback (`com.oculus.environment.prod.dome`) or the package `environment_default` names.

## What counts as a home

An installed package with `com.oculus.environmentVersion` >= 1, or one named `com.oculus.environment.prod.*` /
`com.meta.environment.prod.*` that holds `assets/scene.zip`. No account, no library, no store.

## Your own home

Make a package as spec 48 section 4 describes and install it on the headset. Betta never ships Meta's homes or
skyboxes; the dome is the only room that ships.

## Not done yet

- Animations, the ambient sound and furniture are not loaded (see "Loading a home's scene").
- Passthrough as a home and a downloadable catalogue are not built.
- Nothing here has been seen on a headset.

## Loading a home's scene (spec 48)

| Part | Where | Job |
| --- | --- | --- |
| Scene reader | `xr-home/cpp/scene.c` | Plain C, no GL. Opens `scene.zip`, then `_WORLD_MODEL.gltf.ovrscene`, reads the one `.gltf` and its `.bin`, bakes each node's transform into the vertices, and keeps position, UV, indices, base colour and the `.ktx` picture each mesh uses. Reads KTX 1 headers. Triangles only; float POSITION/TEXCOORD_0; index types 8, 16 and 32 bits. |
| Upload and draw | `xr-home/cpp/env.c` (`env_set_scene`) | Uploads meshes and the ASTC pictures with their mip chains (needs `GL_KHR_texture_compression_astc_ldr`, else a dark stand-in), draws with one small textured shader. No lights: spec 48 says the light is baked. |
| Finding the chosen home | `HomeEnvironmentLoader` | Reads `environment_selected`/`environment_default` as root, copies that package's `assets/scene.zip` into Betta's cache, then the render thread loads it. Any failure leaves the dome. |
| Test | `xr-home/test/run.sh` | Builds a small home with Python (a node moved and scaled, a textured quad, a plain triangle, a KTX file), loads it with `scene.c` under ASan/UBSan, and checks the numbers worked out by hand. Run in CI. |

Read once at start (Home reads the choice when it opens, so a change in Settings shows the next time Home opens).

Unknown until a headset: where the model's origin sits against the floor (Betta puts it on the floor), the model's
facing, and whether the stock Dome's 30 MB loads in time. Not read: animations (the Dome's falling stars), the
ambient sound loop, materials beyond base colour, Clay `.scene` files.

## One headset pass for a home (what to check, what to read)

Install a home (the stock Dome is the biggest test: about 30 MB), pick it in Settings > Display > Homes, then
open Home. Read `adb logcat -s BettaHome`:

| Question | Log line | How to read it |
| --- | --- | --- |
| Did it load, and how long? | `home <pkg> copied for loading: N bytes, X ms`, then `home scene read: ... X ms`, then `home scene upload: ... X ms` | The three times add up to the wait before the home appears. The copy and read run off the render thread, but the upload stalls one frame. |
| Is it too heavy to draw? | the per-second `prof` line: **room** | `room` is the home's cost per frame. At 71 fps a frame is 14 ms, so a `room` above a few ms is a problem. Compare with the dome (also `room`). |
| Where is the floor? | `home scene bounds (metres): x .. y .. z ..` | The floor is drawn at y 0 (the stage floor). If y starts at 0 or a little below, the model's floor is at the stage floor. If it starts at about -1.6, its origin is eye height and Betta must lift it by 1.6 m. |
| Which way does it face? | the same bounds, plus a look | A large extent on one side of z (say z -20..5) shows where the room opens. Judge the facing by eye: stand at the stage centre and note where the main feature (the fireplace in the Dome) is. A turn is a one-line fix once known. |
| Did the pictures work? | `home scene upload: ... N of M pictures on the GPU (astc extension yes/NO)` | Fewer pictures than wanted means the GPU refused a format; those meshes draw dark. |
| Why did it fall back to the dome? | `home scene not loaded: <reason>` or `home <pkg> has no readable scene.zip` | The reason is the file's problem, e.g. "no _WORLD_MODEL.gltf.ovrscene in the scene". |

Mark the answers in this file when known.

## Scene loader versus the stock loader (libshell full read)

From quest1-DECOMP `research/meta-os/guardian-rewrite/` slice s7 rows 208-210
(libshell.so 455911078, firmware v50 `user-49845030443200410`). The aim is
that `scene.c` accepts every file the stock loader accepts.

| Stock rule (read) | scene.c |
|---|---|
| glTF 2.0 only | same |
| Triangles only (mode 4) | skips other modes |
| Index types UNSIGNED_BYTE, SHORT, INT | all three read; fixture now covers BYTE |
| byteStride up to 255 | honoured; fixture now covers stride 16 |
| A mesh used by two nodes is an error | we draw it twice (stock never produces it) |
| Exactly one `.gltf` per `.gltf.ovrscene` | we take the first |
| Skins up to 128 joints, animations (STEP, LINEAR, cubic), morph targets | not drawn: the dome-style scene has no skins yet |
| Material extensions (KHR_texture_transform, basisu, FB_materials_modmap, oculus_*) | ignored; base colour and texture only |

Open: skins and animation are the next gap if a stock home needs them.
Tested on a PC only (`sh xr-home/test/run.sh`); not on a headset.

## Rules from the environment-manager read (2026-12-17)

From a line-by-line read of VrShell's environment manager (v50 `libshell.so`
455911078; quest1-DECOMP `research/meta-os/guardian-rewrite/checklist-s7-libshell-env.md`),
written in `core/HomeEnvironmentLayers` (behaviour only, our code):

- Selected, else default, else the built-in fallback; an empty selected or the
  word `default` means the default. Stock writes the default back into an
  empty selected.
- An image URI (`.ktx`, `.jpg`, `.png`) is a background; anything else a scene.
- Layers merge in a fixed order each frame: Guardian sound, Guardian, disabled,
  app override, selected, sound slot, base. The earlier layer wins a field
  (first-wins is inferred from the order).
- The Guardian layer replaces the home while a Guardian environment exists,
  passthrough is below 100% and setup is not drawing its own scene.
- dt clamped to 1/30 s; modulate steps at speed x dt, speed <= 0 jumps;
  DIM 0.05, visibility dim 0.2.
- Two background slots: the old one stays until the new one loads; a failed
  load keeps the old one.
- glTF corrections to spec 48 (stock loader): STEP interpolation accepted,
  joint limit 128, index types UBYTE/USHORT/UINT, byteStride <= 255, exactly
  one `.gltf` per zip. Betta's `scene.c` draws static meshes only, so the
  joint and animation rules do not apply yet.

Not read: `libshellenv.so` (where the home's facing and use of the floor
height live). Still open: which way a home faces.

### Animation sampler (not wired)

`xr-home/src/main/cpp/anim_sample.c` evaluates a glTF animation track:
LINEAR, STEP and CUBICSPLINE (names case-insensitive, as the stock loader
reads them), slerp for rotations, looping time. The read does not say how
CATMULLROMSPLINE evaluates; it is treated as LINEAR (guess). `scene.c` does
not load animations yet and the renderer does not draw skins, so nothing
calls this; it is the maths for when a stock home needs it. PC tests only.
