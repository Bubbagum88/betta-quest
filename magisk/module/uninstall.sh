#!/system/bin/sh
# Betta system app: run by Magisk when the module is removed (next boot,
# before it deletes the module's folder). Removes what the module leaves
# outside its own folder:
#   - the safe-mode flag (/data/local/tmp/betta-safe), if one was made;
#   - ART's compiled code for /system/priv-app/Betta, and, if Betta's
#     SystemUX was mounted last boot, PackageManager's parse cache and the
#     compiled code for /system/priv-app/SystemUX (so Android reads Meta's
#     again; see post-fs-data.sh);
#   - after the boot completes: the files Betta's SystemUX kept in
#     com.oculus.systemux's data folder (a background job, because that
#     folder may not be readable this early in the boot).
# Android itself removes Betta's package entry and app data at that boot,
# when it finds the system app gone.
MODDIR=${0%/*}
SAFE=${BETTA_SAFE_FLAG:-/data/local/tmp/betta-safe}
CACHE=${BETTA_DALVIK_CACHE:-/data/dalvik-cache}
PKG_CACHE=${BETTA_PKG_CACHE:-/data/system/package_cache}
DATA=${BETTA_SYSTEMUX_DATA:-/data/user/0/com.oculus.systemux}
rm -f "$SAFE"
rm -f "$CACHE"/*/system@priv-app@Betta@*
if [ "$(cat "$MODDIR/systemux_mounted" 2>/dev/null)" = betta ]; then
  rm -rf "$PKG_CACHE"/*
  rm -f "$CACHE"/*/system@priv-app@SystemUX@*
fi
if [ -f "$MODDIR/took_over" ]; then
  rm -f "$CACHE"/*/system@priv-app@SystemUX@*
  nohup sh -c '
    for _ in $(seq 1 120); do
      [ "$(getprop sys.boot_completed)" = 1 ] && break; sleep 5
    done
    rm -rf "$1/app_betta" "$1"/shared_prefs/betta_*.xml' sh "$DATA" >/dev/null 2>&1 &
fi
log -t betta_system "module removed: flag and compiled code deleted" 2>/dev/null
exit 0
