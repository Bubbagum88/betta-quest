#!/bin/sh
# Tests the Betta system-app module on a PC: the zip build (with a stub
# aapt2), the boot decision in post-fs-data.sh and service.sh, and what
# uninstall.sh leaves. Run: sh magisk/test/run.sh
set -u
HERE=$(cd "$(dirname "$0")" && pwd)
MOD=$HERE/../module
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
B=$T/bin; mkdir -p "$B"
fail=0
check() { if eval "$2"; then echo "PASS $1"; else echo "FAIL $1"; fail=1; fi; }

cat > "$B/aapt2" <<'X'
#!/bin/sh
case "$2" in
  badging) echo "package: name='${STUB_PKG:-io.github.bubbagum88.betta}' versionCode='11' versionName='0.11' platformBuildVersionName='14'" ;;
  permissions) echo "package: io.github.bubbagum88.betta"
    echo "uses-permission: name='android.permission.PACKAGE_USAGE_STATS'"
    echo "uses-permission: name='android.permission.REQUEST_DELETE_PACKAGES'"
    echo "uses-permission: name='com.oculus.vrshell.VrNotificationServicePermission'"
    echo "uses-permission: name='android.permission.PACKAGE_USAGE_STATS'" ;;
esac
X
printf '#!/bin/sh\nexit 0\n' > "$B/log"
cat > "$B/getprop" <<'X'
#!/bin/sh
[ "${1:-}" = sys.boot_completed ] && cat "$BOOTED" 2>/dev/null
exit 0
X
printf '#!/bin/sh\nexit 0\n' > "$B/sleep"
chmod +x "$B"/*
export PATH="$B:$PATH" AAPT2=$B/aapt2 BOOTED=$T/booted

echo "== the source module"
check "no state files in the source" '[ -z "$(ls "$MOD" | grep -E "^(remove|disable|skip_mount|boot_tries|tripped)$")" ]'

echo "== the zip"
echo apk > "$T/betta.apk"
sh "$HERE/../build-zip.sh" "$T/betta.apk" "$T/out/betta-system.zip" >/dev/null
check "zip built" '[ -f "$T/out/betta-system.zip" ]'
Z=$T/z; mkdir -p "$Z"; (cd "$Z" && unzip -q "$T/out/betta-system.zip")
X=$Z/system/etc/permissions/privapp-permissions-betta.xml
check "APK at system/priv-app/Betta/Betta.apk" '[ -f "$Z/system/priv-app/Betta/Betta.apk" ]'
check "every requested permission listed once" '[ "$(grep -c "<permission " "$X")" = 3 ] && grep -q "name=\"android.permission.PACKAGE_USAGE_STATS\"" "$X"'
check "list is for Betta's package" 'grep -q "privapp-permissions package=\"io.github.bubbagum88.betta\"" "$X"'
check "module.prop has id and version" 'grep -qx "id=betta_system" "$Z/module.prop" && grep -qx "versionCode=11" "$Z/module.prop"'
check "installer present" '[ -f "$Z/META-INF/com/google/android/update-binary" ] && grep -qx "#MAGISK" "$Z/META-INF/com/google/android/updater-script"'
check "nothing under system/ touches SystemUX" '[ -z "$(find "$Z/system" -iname "*systemux*")" ]'
STUB_PKG=com.example.other sh "$HERE/../build-zip.sh" "$T/betta.apk" "$T/out/bad.zip" >/dev/null 2>&1
check "refuses an APK that isn't Betta" '[ ! -f "$T/out/bad.zip" ]'

echo "== boot decisions"
M=$T/modules/betta_system
export BETTA_SAFE_FLAG=$T/local-tmp/betta-safe
mkdir -p "$T/local-tmp"
fresh() { rm -rf "$M"; mkdir -p "$M"; cp "$MOD"/*.sh "$M/"; rm -f "$BETTA_SAFE_FLAG" "$BOOTED"; }
boot() { sh "$M/post-fs-data.sh"; }          # a boot that never completes
booted() { echo 1 > "$BOOTED"; sh "$M/service.sh"; }

fresh; boot
check "first boot: mounted" '[ ! -e "$M/skip_mount" ]'
booted
check "completed boot resets the count" '[ "$(cat "$M/boot_tries")" = 0 ]'

fresh; touch "$BETTA_SAFE_FLAG"; boot
check "safe flag: not mounted" '[ -e "$M/skip_mount" ]'
rm -f "$BETTA_SAFE_FLAG"; boot
check "flag removed: mounted again" '[ ! -e "$M/skip_mount" ]'

fresh; boot; boot
check "second unfinished boot: still mounted" '[ ! -e "$M/skip_mount" ]'
boot
check "third boot after 2 unfinished: off" '[ -e "$M/skip_mount" ] && [ -f "$M/tripped" ]'
booted; boot
check "stays off after a good boot (no flip-flop)" '[ -e "$M/skip_mount" ]'
rm -f "$M/tripped"; boot
check "tripped removed: on again" '[ ! -e "$M/skip_mount" ]'

fresh; echo garbage > "$M/boot_tries"; boot
check "a bad count file reads as 0" '[ ! -e "$M/skip_mount" ] && [ "$(cat "$M/boot_tries")" = 1 ]'

echo "== uninstall leaves nothing"
fresh; touch "$BETTA_SAFE_FLAG"
export BETTA_DALVIK_CACHE=$T/dalvik-cache
mkdir -p "$BETTA_DALVIK_CACHE/arm64" "$BETTA_DALVIK_CACHE/arm"
touch "$BETTA_DALVIK_CACHE/arm64/system@priv-app@Betta@Betta.apk@classes.dex" \
      "$BETTA_DALVIK_CACHE/arm64/system@priv-app@Betta@Betta.apk@classes.vdex" \
      "$BETTA_DALVIK_CACHE/arm/system@priv-app@VrShell@VrShell.apk@classes.dex"
sh "$M/uninstall.sh"
check "safe flag deleted" '[ ! -e "$BETTA_SAFE_FLAG" ]'
check "Betta's compiled code deleted" '[ -z "$(ls "$BETTA_DALVIK_CACHE"/*/ | grep Betta)" ]'
check "other apps' compiled code kept" '[ -f "$BETTA_DALVIK_CACHE/arm/system@priv-app@VrShell@VrShell.apk@classes.dex" ]'

[ $fail = 0 ] && echo "RESULT: all passed" || echo "RESULT: FAILED"
exit $fail
