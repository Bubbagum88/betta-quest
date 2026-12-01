#!/system/bin/sh
# Betta system app: run by Magisk when the module is removed (next boot,
# before it deletes the module's folder). Removes what the module leaves
# outside its own folder:
#   - the safe-mode flag (/data/local/tmp/betta-safe), if one was made;
#   - ART's compiled code for /system/priv-app/Betta in /data/dalvik-cache.
# Android itself removes Betta's package entry and app data at that boot,
# when it finds the system app gone.
SAFE=${BETTA_SAFE_FLAG:-/data/local/tmp/betta-safe}
CACHE=${BETTA_DALVIK_CACHE:-/data/dalvik-cache}
rm -f "$SAFE"
rm -f "$CACHE"/*/system@priv-app@Betta@*
log -t betta_system "module removed: flag and compiled code deleted" 2>/dev/null
exit 0
