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

- Betta Home does not load a chosen `scene.zip` yet (glTF + ASTC KTX, spec 48 sections 3 to 4). Until then it
  draws the dome for any choice; Meta's renderer draws the chosen home where it is still running.
- Passthrough as a home, furniture (`.clay`), and a downloadable catalogue are not built.
- Nothing here has been seen on a headset.
