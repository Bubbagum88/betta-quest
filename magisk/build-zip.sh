#!/bin/sh
# Builds the Betta system-app Magisk module from a Betta APK:
#   sh magisk/build-zip.sh path/to/betta.apk out/betta-system.zip [betta-systemux.apk]
# The privapp-permissions list is made from the APK's own permission
# requests, so it can never miss one. (On Android 10, a privileged app asking
# for a privileged platform permission that isn't on its list stops
# system_server at boot when ro.control_privapp_permissions=enforce.)
# Needs aapt2 (Android build-tools): set AAPT2, or it is looked for on PATH
# and in $ANDROID_HOME/build-tools.
set -eu
APK=$1
SUX=
OUT=$2
HERE=$(cd "$(dirname "$0")" && pwd)
PKG=io.github.bubbagum88.betta

AAPT2=${AAPT2:-$(command -v aapt2 || ls -d "${ANDROID_HOME:-/nonexistent}"/build-tools/*/aapt2 2>/dev/null | sort -V | tail -1)}
[ -x "$AAPT2" ] || { echo "aapt2 not found" >&2; exit 1; }

badging=$("$AAPT2" dump badging "$APK")
pkg=$(echo "$badging" | sed -n "s/^package: name='\([^']*\)'.*/\1/p")
code=$(echo "$badging" | sed -n "s/^package: .*versionCode='\([^']*\)'.*/\1/p")
ver=$(echo "$badging" | sed -n "s/^package: .*versionName='\([^']*\)'.*/\1/p")
[ "$pkg" = "$PKG" ] || { echo "not Betta: package '$pkg'" >&2; exit 1; }

T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
cp -r "$HERE/module/." "$T/"
mkdir -p "$T/system/priv-app/Betta" "$T/system/etc/permissions"
cp "$APK" "$T/system/priv-app/Betta/Betta.apk"

# privapp_xml PACKAGE APK: a privapp-permissions list of every permission the
# APK asks for.
privapp_xml() {
  echo '<?xml version="1.0" encoding="utf-8"?>'
  echo '<!-- Made by magisk/build-zip.sh from the APK: every permission it asks for. -->'
  echo '<permissions>'
  echo "    <privapp-permissions package=\"$1\">"
  "$AAPT2" dump permissions "$2" | sed -n "s/^uses-permission: name='\([^']*\)'.*/\1/p" | sort -u |
    while read -r p; do echo "        <permission name=\"$p\"/>"; done
  echo '    </privapp-permissions>'
  echo '</permissions>'
}
privapp_xml "$PKG" "$APK" > "$T/system/etc/permissions/privapp-permissions-betta.xml"
perms=$(grep -c '<permission ' "$T/system/etc/permissions/privapp-permissions-betta.xml")

# Optional third argument: Betta's system build (package com.oculus.systemux)
# for betta mode. It goes in systemux/, outside system/, so it is mounted only
# when post-fs-data.sh chooses betta mode.
if [ $# -ge 3 ]; then
  SUX=$3
  sux_pkg=$("$AAPT2" dump badging "$SUX" | sed -n "s/^package: name='\([^']*\)'.*/\1/p")
  [ "$sux_pkg" = com.oculus.systemux ] || { echo "not a com.oculus.systemux build: '$sux_pkg'" >&2; exit 1; }
  mkdir -p "$T/systemux"
  cp "$SUX" "$T/systemux/SystemUX.apk"
  privapp_xml com.oculus.systemux "$SUX" > "$T/systemux/privapp-permissions-betta-systemux.xml"
fi

cat > "$T/module.prop" <<EOF
id=betta_system
name=Betta system app
version=$ver
versionCode=$code
author=Bubbagum88
description=Betta as a system app; in betta mode it replaces Meta's SystemUX. Back to Meta's with no UI: adb shell touch /data/local/tmp/betta-safe, then reboot.
EOF

rm -f "$OUT"
mkdir -p "$(dirname "$OUT")"
OUT_ABS=$(cd "$(dirname "$OUT")" && pwd)/$(basename "$OUT")
(cd "$T" && zip -qr -X "$OUT_ABS" .)
echo "$OUT: Betta $ver ($code), $perms permissions listed${SUX:+, with Betta's SystemUX build for betta mode}"
