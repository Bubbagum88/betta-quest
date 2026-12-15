# Putting Betta into the LineageOS image

For the Lineage thread's test images and the device tree. CI on the
`lineage` branch builds the files below; this page says where each goes,
what it needs, and what is still open. Nothing here has been run in an image
yet.

## What CI produces

Every push to `lineage` builds a **release** APK (not debuggable) and runs
`tools/lineage-image.sh` on it. The artifact `betta-r<run>-<commit>`
contains `betta-r<run>-<commit>-lineage-image.tar.gz`, and the job prints
its `MANIFEST.txt` as notices on the run (readable without downloading).

| File in the tarball | Goes to | Mode | Owner | SELinux label |
| --- | --- | --- | --- | --- |
| `system/priv-app/Betta/Betta.apk` | `/system/priv-app/Betta/Betta.apk` | 0644 | root:root | `u:object_r:system_file:s0` |
| `system/etc/permissions/privapp-permissions-betta.xml` | `/system/etc/permissions/privapp-permissions-betta.xml` | 0644 | root:root | `u:object_r:system_file:s0` |

Directories 0755. In a build tree that is a prebuilt app: the APK is
already signed (`certificate: PRESIGNED`), `privileged: true`, and its
dexopt is left to the image (`dex_preopt` on is fine). Do not re-sign it:
the root service pins the signing certificate.

- **The permission list** is made from the APK's own requests, so it cannot
  miss one. With `ro.control_privapp_permissions=enforce` a priv-app asking
  for a privileged permission that isn't listed stops system_server at boot.
  Our test images left that property unset; check the final build's value.
- **Native libraries:** the APK carries Betta Home's `arm64-v8a` library.
  It loads straight from the APK only if stored uncompressed and aligned; the
  manifest says whether it is. If the image tooling recompresses the APK,
  extract the libraries to `/system/priv-app/Betta/lib/arm64/` instead.
- **Betta needs no other system file.** Its Settings and Home reach hardware
  through the root helper that `betta_rootd` starts (see LINEAGE-MAP.md,
  section 3).

## The signing key (blocker for any shared image)

`betta_rootd` pins Betta's signing certificate. Today CI has **no signing
secret**, so every build, release included, is signed with the debug key
committed in this repository, whose private key is public. Anyone could sign
an APK with it. That is fine for bring-up on one headset and not for
anything shared.

The manifest says which key signed the APK ("DEBUG KEY" or "release key") and
prints its SHA-256: that is the value for `/system/etc/betta_rootd.conf`.

What the maintainer has to do (once, on his PC; Claude never sees the key).
Run these in a PowerShell window in a folder you choose to keep the key in,
and keep a backup of `betta-release.keystore` outside the repository: if it
is lost, Betta can never update on a headset again.

```
keytool -genkeypair -v -keystore betta-release.keystore -alias betta -keyalg RSA -keysize 4096 -validity 36500
gh secret set BETTA_KEYSTORE_B64 -R Bubbagum88/betta-quest -b ([Convert]::ToBase64String([IO.File]::ReadAllBytes("betta-release.keystore")))
gh secret set BETTA_KEY_ALIAS -R Bubbagum88/betta-quest -b betta
gh secret set BETTA_KEYSTORE_PASSWORD -R Bubbagum88/betta-quest
```

The last command asks for the keystore password he chose in the first. The
key password defaults to the same. The next CI run on `lineage` then signs
with it, and its manifest shows the new certificate to pin. Headsets running
stock Betta signed with the old key can't update to this one; the Lineage
build has no installs yet, so that costs nothing there.

## Home, and what is not decided

- **Betta Home is a HOME app now** (isaac's choice 12-15). The `HomeSlot`
  alias is enabled in the APK. If Home can't start (no OpenXR runtime yet,
  no panel), it opens Betta's flat screen instead, so the headset keeps a
  launcher. Trebuchet stays in the image as a second HOME app; with two,
  Android asks which to use until one is picked as the default (or
  `cmd package set-home-activity io.github.bubbagum88.betta/.HomeSlot`).
  Not run on a headset yet.
- **Making it the default home in the image** (a role setting or removing
  Trebuchet) is open. I have not verified how Android 10 picks the default
  holder of the home role on LineageOS 17.1, so that needs checking in the
  tree before it is written down here.
- **Notification access, usage access and app-ops** (the dock's recents and
  the notifications panel) are user grants on stock. The image can
  pre-grant them; which ones to grant and how is the next thing to settle
  with the Lineage thread.

## Order

1. Image with the debug-signed build, pinned to the cert the manifest prints:
   check it boots, Settings opens, the helper answers.
2. Maintainer sets the signing secret; the next build's cert replaces the pin.
3. Drop Trebuchet only after Home has run.
