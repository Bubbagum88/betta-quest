#!/system/bin/sh
# Read-only checks before the Betta system-app module goes on a headset.
# Changes nothing. Run as the adb shell user (no root needed):
#   adb push magisk/preflight.sh /data/local/tmp/
#   adb shell sh /data/local/tmp/preflight.sh > betta-preflight.txt
echo "== device"
for p in ro.product.device ro.build.version.sdk ro.build.fingerprint \
         ro.control_privapp_permissions ro.adb.secure persist.adb.tcp.port; do
  echo "$p=$(getprop $p)"
done

echo "== Magisk (version decides whether skip_mount set at boot works the same boot)"
magisk -v 2>/dev/null; magisk -V 2>/dev/null
ls /data/adb/modules 2>/dev/null || echo "(modules folder not readable as shell: normal)"

echo "== Betta now"
pm path io.github.bubbagum88.betta
dumpsys package io.github.bubbagum88.betta | grep -E 'versionCode|codePath|pkgFlags|privateFlags|signatures' | head -8

echo "== SystemUX and VrShell (path, flags)"
for p in com.oculus.systemux com.oculus.vrshell; do
  pm path $p
  dumpsys package $p | grep -E 'codePath|privateFlags|sharedUser' | head -4
done

echo "== privapp-permissions files"
ls /system/etc/permissions /product/etc/permissions /vendor/etc/permissions 2>/dev/null | grep -i privapp

echo "== protection levels: com.oculus.* and VrShell permissions (with the declaring package)"
pm list permissions -f 2>/dev/null | awk '
  /^\+ permission:/ { name=$2; sub("permission:","",name); show=(name ~ /^com\.oculus\./) }
  show && /package:|protectionLevel:/ { print name "  " $0 }'

echo "== done"
