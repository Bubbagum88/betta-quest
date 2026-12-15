#!/bin/sh
# Lays out what goes into the LineageOS image for Betta, from a RELEASE APK:
#   sh tools/lineage-image.sh path/to/betta-release.apk out-dir
# It makes out-dir/system/priv-app/Betta/Betta.apk, the privapp-permissions
# list (made from the APK's own permission requests, so it can't miss one),
# and out-dir/MANIFEST.txt: every file with its path, mode and owner, the
# signing certificate's SHA-256 (the value betta_rootd pins), and checks.
# Needs aapt2, apksigner and zipalign from Android build-tools (set
# BUILD_TOOLS, or ANDROID_HOME).
set -eu
APK=$1
OUT=$2
HERE=$(cd "$(dirname "$0")" && pwd)
PKG=io.github.bubbagum88.betta

BT=${BUILD_TOOLS:-$(ls -d "${ANDROID_HOME:-/nonexistent}"/build-tools/* 2>/dev/null | sort -V | tail -1)}
[ -x "$BT/aapt2" ] && [ -x "$BT/apksigner" ] || { echo "build-tools not found (set BUILD_TOOLS)" >&2; exit 1; }

badging=$("$BT/aapt2" dump badging "$APK")
pkg=$(echo "$badging" | sed -n "s/^package: name='\([^']*\)'.*/\1/p")
code=$(echo "$badging" | sed -n "s/^package: .*versionCode='\([^']*\)'.*/\1/p")
ver=$(echo "$badging" | sed -n "s/^package: .*versionName='\([^']*\)'.*/\1/p")
[ "$pkg" = "$PKG" ] || { echo "not Betta: package '$pkg'" >&2; exit 1; }
if echo "$badging" | grep -q "application-debuggable"; then
  echo "refusing: this APK is debuggable. Use the release build." >&2; exit 1
fi

signer=$("$BT/apksigner" verify --print-certs "$APK" 2>&1 || true)
cert=$(echo "$signer" | sed -n 's/.*certificate SHA-256 digest: *//p' | head -1)
if [ -z "$cert" ]; then
  echo "could not read the signing certificate; apksigner said:" >&2
  echo "$signer" >&2
  exit 1
fi
# The committed debug key's certificate, from the keystore in this repository.
debug_cert=$(keytool -list -v -keystore "$HERE/../app/betta-debug.keystore" -storepass android 2>/dev/null |
  sed -n 's/^[[:space:]]*SHA256:[[:space:]]*//p' | head -1 | tr -d ':' | tr 'A-F' 'a-f')
if [ -z "$debug_cert" ]; then
  keynote="UNKNOWN (could not read the debug key's certificate to compare)"
elif [ "$cert" = "$debug_cert" ]; then
  keynote="DEBUG KEY (its private key is public in this repository): bring-up only, never in a shared image"
else
  keynote="not the committed debug key"
fi

rm -rf "$OUT"
mkdir -p "$OUT/system/priv-app/Betta" "$OUT/system/etc/permissions"
cp "$APK" "$OUT/system/priv-app/Betta/Betta.apk"
{
  echo '<?xml version="1.0" encoding="utf-8"?>'
  echo '<!-- Made by tools/lineage-image.sh from the APK: every permission it asks for. -->'
  echo '<permissions>'
  echo "    <privapp-permissions package=\"$PKG\">"
  "$BT/aapt2" dump permissions "$APK" | sed -n "s/^uses-permission: name='\([^']*\)'.*/\1/p" | sort -u |
    while read -r p; do echo "        <permission name=\"$p\"/>"; done
  echo '    </privapp-permissions>'
  echo '</permissions>'
} > "$OUT/system/etc/permissions/privapp-permissions-betta.xml"

# Native libraries: loaded straight from the APK only if stored uncompressed
# and page aligned; otherwise the image has to carry them under lib/arm64.
libs=$(unzip -Z "$APK" 'lib/*' 2>/dev/null | sed -n 's/.*\(lib\/[^ ]*\.so\).*/\1/p' | tr '\n' ' ')
stored=$(unzip -Z "$APK" 'lib/*' 2>/dev/null | grep -c ' stor ' || true)
total=$(unzip -Z "$APK" 'lib/*' 2>/dev/null | grep -c '\.so' || true)
if "$BT/zipalign" -c -P 16 4 "$APK" >/dev/null 2>&1; then align="zipalign -P 16 4: ok"; else align="zipalign -P 16 4: NOT aligned"; fi
perms=$(grep -c '<permission ' "$OUT/system/etc/permissions/privapp-permissions-betta.xml")

{
  echo "Betta $ver (versionCode $code), package $PKG"
  echo "signing certificate SHA-256: $cert"
  echo "signing key: $keynote"
  echo
  echo "Files (owner root:root; SELinux label u:object_r:system_file:s0 for both):"
  echo "  mode 0644  /system/priv-app/Betta/Betta.apk"
  echo "  mode 0644  /system/etc/permissions/privapp-permissions-betta.xml  ($perms permissions)"
  echo "  directories 0755"
  echo
  echo "Native libraries in the APK: $total ($stored stored uncompressed): $libs"
  echo "$align"
  echo "APK size: $(wc -c < "$APK") bytes"
} > "$OUT/MANIFEST.txt"
cat "$OUT/MANIFEST.txt"
