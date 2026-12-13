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
  badging) case "$3" in *systemux*) STUB_PKG=${STUB_SUX_PKG:-com.oculus.systemux} ;; esac
    echo "package: name='${STUB_PKG:-io.github.bubbagum88.betta}' versionCode='11' versionName='0.11' platformBuildVersionName='14'" ;;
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
# pidof: prints the next line of $PIDS each call (empty = not running).
cat > "$B/pidof" <<'X'
#!/bin/sh
n=$(cat "$PIDS.n" 2>/dev/null || echo 1); sed -n "${n}p" "$PIDS"; echo $((n + 1)) > "$PIDS.n"
X
chmod +x "$B"/*
# logcat: prints $CRASHES (the am_crash events buffer).
# With "-b events" it prints $CRASHES; otherwise (the main buffer) $REFUSALS.
# A "-s TAG" filter on the main buffer prints nothing, as on the headset:
# VrShell's tags carry a prefix ("[SHL] PanelServiceConnection").
cat > "$B/logcat" <<'X'
#!/bin/sh
case " $* " in
  *" events "*) cat "$CRASHES" 2>/dev/null ;;
  *" -s "*) ;;
  *) cat "$REFUSALS" 2>/dev/null ;;
esac
X
chmod +x "$B/logcat"
export PATH="$B:$PATH" AAPT2=$B/aapt2 BOOTED=$T/booted PIDS=$T/pids CRASHES=$T/crashes REFUSALS=$T/refusals BETTA_HEALTH_WATCH=60
refusal_lines() { : > "$REFUSALS"; for i in $(seq 1 "$1"); do echo "I [SHL] PanelServiceConnection: verifyFirstPartyUID Failure:  Expected APK 'com.oculus.systemux' to be signed with trusted certificate; failing authentication." >> "$REFUSALS"; done; }
crash_lines() { : > "$CRASHES"; for i in $(seq 1 "$1"); do echo "I am_crash: [10$i,0,com.oculus.systemux,1,java.lang.RuntimeException]" >> "$CRASHES"; done; }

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

echo apk > "$T/betta-systemux.apk"
sh "$HERE/../build-zip.sh" "$T/betta.apk" "$T/out/full.zip" "$T/betta-systemux.apk" >/dev/null
F=$T/f; mkdir -p "$F"; (cd "$F" && unzip -q "$T/out/full.zip")
check "SystemUX build kept outside system/" '[ -f "$F/systemux/SystemUX.apk" ] && [ -z "$(find "$F/system" -iname "*systemux*")" ]'
check "its own permission list, for com.oculus.systemux" 'grep -q "package=\"com.oculus.systemux\"" "$F/systemux/privapp-permissions-betta-systemux.xml"'
STUB_SUX_PKG=com.example.other sh "$HERE/../build-zip.sh" "$T/betta.apk" "$T/out/bad2.zip" "$T/betta-systemux.apk" >/dev/null 2>&1
check "refuses a SystemUX build with another package" '[ ! -f "$T/out/bad2.zip" ]'

echo "== boot decisions"
M=$T/modules/betta_system
export BETTA_SAFE_FLAG=$T/local-tmp/betta-safe
mkdir -p "$T/local-tmp"
fresh() { rm -rf "$M"; mkdir -p "$M"; cp "$MOD"/*.sh "$M/"; rm -f "$BETTA_SAFE_FLAG" "$BOOTED" "$PIDS.n"; : > "$PIDS"; }
with_sux() { cp -r "$F/systemux" "$M/"; }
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

echo "== betta mode (replace Meta's SystemUX)"
fresh; boot
check "meta by default: SystemUX untouched" '[ ! -e "$M/system/priv-app/SystemUX" ] && [ "$(cat "$M/active_mode")" = meta ]'
fresh; echo betta > "$M/mode"; boot
check "betta mode without the build: falls back to meta" '[ ! -e "$M/system/priv-app/SystemUX" ] && [ "$(cat "$M/active_mode")" = meta ]'
fresh; with_sux; echo betta > "$M/mode"; boot
check "betta mode: Meta's folder replaced (.replace)" '[ -f "$M/system/priv-app/SystemUX/.replace" ]'
check "betta mode: Betta's build in its place" '[ -f "$M/system/priv-app/SystemUX/SystemUX.apk" ] && [ -f "$M/system/etc/permissions/privapp-permissions-betta-systemux.xml" ]'
touch "$BETTA_SAFE_FLAG"; boot
check "safe flag in betta mode: nothing mounted, Meta's back" '[ -e "$M/skip_mount" ] && [ ! -e "$M/system/priv-app/SystemUX" ]'
rm -f "$BETTA_SAFE_FLAG"; echo meta > "$M/mode"; boot
check "mode back to meta: takeover removed" '[ ! -e "$M/system/priv-app/SystemUX" ] && [ ! -e "$M/system/etc/permissions/privapp-permissions-betta-systemux.xml" ]'

fresh; with_sux; echo betta > "$M/mode"; boot; : > "$CRASHES"; : > "$PIDS"; booted
check "SystemUX not running (headset asleep): not tripped" '[ ! -f "$M/tripped" ]'
fresh; with_sux; echo betta > "$M/mode"; boot; crash_lines 2; booted
check "2 crashes: not tripped" '[ ! -f "$M/tripped" ]'
fresh; with_sux; echo betta > "$M/mode"; boot; crash_lines 3; booted
check "3 crashes: tripped" '[ -f "$M/tripped" ]'
fresh; with_sux; echo betta > "$M/mode"; boot; : > "$CRASHES"; refusal_lines 2; booted
check "2 panel refusals: not tripped" '[ ! -f "$M/tripped" ]'
fresh; with_sux; echo betta > "$M/mode"; boot; : > "$CRASHES"; refusal_lines 3; booted
check "3 panel refusals (no trust hook): tripped" '[ -f "$M/tripped" ] && grep -q "refused" "$M/tripped"'
: > "$REFUSALS"
boot
check "next boot after that: Meta's SystemUX" '[ -e "$M/skip_mount" ] && [ ! -e "$M/system/priv-app/SystemUX" ]'
fresh; with_sux; echo betta > "$M/mode"; boot
printf 'I am_crash: [2101,0,com.oculus.vrshell,1,x]\nI am_crash: [2102,0,com.oculus.vrshell,1,x]\nI am_crash: [2103,0,com.oculus.vrshell,1,x]\n' > "$CRASHES"; booted
check "VrShell crash loop counts" '[ -f "$M/tripped" ]'
fresh; with_sux; echo betta > "$M/mode"; boot
printf 'I am_crash: [2101,0,com.oculus.guardian,1,x]\nI am_crash: [2102,0,com.oculus.guardian,1,x]\nI am_crash: [2103,0,com.oculus.guardian,1,x]\n' > "$CRASHES"; booted
check "other apps' crashes don't count" '[ ! -f "$M/tripped" ]'

echo "== package cache cleared when SystemUX changes"
export BETTA_PKG_CACHE=$T/package_cache BETTA_DALVIK_CACHE=$T/dalvik-cache
seed() { mkdir -p "$BETTA_PKG_CACHE/abc" "$BETTA_DALVIK_CACHE/arm64"; touch "$BETTA_PKG_CACHE/abc/SystemUX-0" \
  "$BETTA_DALVIK_CACHE/arm64/system@priv-app@SystemUX@SystemUX.apk@classes.dex" \
  "$BETTA_DALVIK_CACHE/arm64/system@priv-app@VrShell@VrShell.apk@classes.dex"; }
cleared() { [ -z "$(ls -A "$BETTA_PKG_CACHE")" ] && [ ! -e "$BETTA_DALVIK_CACHE/arm64/system@priv-app@SystemUX@SystemUX.apk@classes.dex" ]; }
ok_boot() { echo 0 > "$M/boot_tries"; boot; }   # a boot after a completed one
kept() { [ -f "$BETTA_PKG_CACHE/abc/SystemUX-0" ] && [ -f "$BETTA_DALVIK_CACHE/arm64/system@priv-app@SystemUX@SystemUX.apk@classes.dex" ]; }
fresh; seed; ok_boot
check "meta mode first boot: cache kept" 'kept'
fresh; with_sux; echo betta > "$M/mode"; seed; ok_boot
check "meta -> betta: cache cleared" 'cleared'
check "other apps' compiled code kept" '[ -f "$BETTA_DALVIK_CACHE/arm64/system@priv-app@VrShell@VrShell.apk@classes.dex" ]'
seed; ok_boot
check "betta -> betta: cache kept" 'kept'
seed; touch "$BETTA_SAFE_FLAG"; ok_boot
check "betta -> safe flag: cache cleared" 'cleared'
rm -f "$BETTA_SAFE_FLAG"; seed; ok_boot
check "safe flag removed -> betta: cache cleared" 'cleared'
seed; echo "test" > "$M/tripped"; ok_boot
check "betta -> tripped: cache cleared" 'cleared'
rm -f "$M/tripped"; echo meta > "$M/mode"; seed; ok_boot
check "tripped -> meta: cache kept" 'kept'
fresh; with_sux; echo betta > "$M/mode"; ok_boot; seed; sh "$M/uninstall.sh"
check "uninstall after betta mode: cache cleared" 'cleared'
fresh; seed; ok_boot; sh "$M/uninstall.sh"
check "uninstall after meta mode: package cache kept" '[ -f "$BETTA_PKG_CACHE/abc/SystemUX-0" ]'
rm -rf "$BETTA_PKG_CACHE" "$BETTA_DALVIK_CACHE"

D=$T/sux-data; export BETTA_SYSTEMUX_DATA=$D
mkdir -p "$D/app_betta" "$D/shared_prefs"; touch "$D/shared_prefs/betta_pins.xml" "$D/shared_prefs/meta_own.xml"
fresh; boot; booted
check "meta mode: Betta's files gone from SystemUX's data" '[ ! -e "$D/app_betta" ] && [ ! -e "$D/shared_prefs/betta_pins.xml" ]'
check "meta mode: Meta's own files kept" '[ -f "$D/shared_prefs/meta_own.xml" ]'

echo "== uninstall leaves nothing"
fresh; touch "$BETTA_SAFE_FLAG"
export BETTA_DALVIK_CACHE=$T/dalvik-cache
mkdir -p "$BETTA_DALVIK_CACHE/arm64" "$BETTA_DALVIK_CACHE/arm"
touch "$BETTA_DALVIK_CACHE/arm64/system@priv-app@Betta@Betta.apk@classes.dex" \
      "$BETTA_DALVIK_CACHE/arm64/system@priv-app@Betta@Betta.apk@classes.vdex" \
      "$BETTA_DALVIK_CACHE/arm/system@priv-app@VrShell@VrShell.apk@classes.dex" \
      "$BETTA_DALVIK_CACHE/arm64/system@priv-app@SystemUX@SystemUX.apk@classes.dex"
sh "$M/uninstall.sh"
check "safe flag deleted" '[ ! -e "$BETTA_SAFE_FLAG" ]'
check "Betta's compiled code deleted" '[ -z "$(ls "$BETTA_DALVIK_CACHE"/*/ | grep Betta)" ]'
check "SystemUX's compiled code kept when betta mode was never used" '[ -f "$BETTA_DALVIK_CACHE/arm64/system@priv-app@SystemUX@SystemUX.apk@classes.dex" ]'
fresh; touch "$M/took_over"; mkdir -p "$D/app_betta"; touch "$D/shared_prefs/betta_pins.xml"; echo 1 > "$BOOTED"
sh "$M/uninstall.sh"; sleep_real=$(command -v -p sleep); "$sleep_real" 1 2>/dev/null || /bin/sleep 1
check "after betta mode: Betta's SystemUX compiled code deleted" '[ ! -e "$BETTA_DALVIK_CACHE/arm64/system@priv-app@SystemUX@SystemUX.apk@classes.dex" ]'
check "after betta mode: Betta's files gone from SystemUX's data" '[ ! -e "$D/app_betta" ] && [ ! -e "$D/shared_prefs/betta_pins.xml" ] && [ -f "$D/shared_prefs/meta_own.xml" ]'
check "other apps' compiled code kept" '[ -f "$BETTA_DALVIK_CACHE/arm/system@priv-app@VrShell@VrShell.apk@classes.dex" ]'

[ $fail = 0 ] && echo "RESULT: all passed" || echo "RESULT: FAILED"
exit $fail
