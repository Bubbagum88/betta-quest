#!/system/bin/sh
# Betta system app: decides, at every boot, whether Betta is mounted as a
# privileged system app (/system/priv-app/Betta) this boot.
#
# Magisk runs this before it mounts any module and reads skip_mount after it,
# so creating or removing skip_mount here takes effect on this boot.
#
# Betta is NOT mounted (skip_mount) when:
#   - $SAFE exists. The adb shell user can create it with no root and no UI:
#       adb shell touch /data/local/tmp/betta-safe
#       adb reboot
#   - the last 2 boots never reached sys.boot_completed (service.sh resets
#     the count once a boot completes). It then stays off ($MODDIR/tripped)
#     until someone removes tripped or reinstalls the module, so it can't
#     flip between a bad boot and a good one.
# Nothing here touches Meta's SystemUX: with Betta not mounted, the headset
# is exactly as it was before the module.
MODDIR=${0%/*}
SAFE=${BETTA_SAFE_FLAG:-/data/local/tmp/betta-safe}
TRIES=$MODDIR/boot_tries
MAX_TRIES=2

say() { log -t betta_system "$*" 2>/dev/null; echo "$*" >> "$MODDIR/last_boot.log"; }
: > "$MODDIR/last_boot.log"

tries=$(cat "$TRIES" 2>/dev/null)
case "$tries" in ''|*[!0-9]*) tries=0 ;; esac

if [ "$tries" -ge "$MAX_TRIES" ] && [ ! -f "$MODDIR/tripped" ]; then
  echo "$tries boots in a row did not complete" > "$MODDIR/tripped"
fi

if [ -f "$SAFE" ]; then
  touch "$MODDIR/skip_mount"
  echo 0 > "$TRIES"
  say "off: $SAFE exists"
elif [ -f "$MODDIR/tripped" ]; then
  touch "$MODDIR/skip_mount"
  echo 0 > "$TRIES"
  say "off: $(cat "$MODDIR/tripped"); remove $MODDIR/tripped to try again"
else
  rm -f "$MODDIR/skip_mount"
  echo $((tries + 1)) > "$TRIES"
  say "on: Betta mounted in /system/priv-app (boot try $((tries + 1)) of $MAX_TRIES)"
fi
