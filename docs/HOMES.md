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
