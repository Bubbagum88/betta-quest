#!/system/bin/sh
# Betta system app: decides, at every boot, what is mounted this boot.
#
# Magisk runs this before it mounts any module and reads skip_mount and the
# module's system/ folder after it, so what this script sets takes effect on
# this boot.
#
# Two modes, chosen by $MODDIR/mode (needs root to write):
#   meta  (default)  Betta in /system/priv-app/Betta, next to Meta's SystemUX.
#   betta            Meta's /system/priv-app/SystemUX hidden; Betta's system
#                    build (package com.oculus.systemux, from
#                    $MODDIR/systemux/) mounted in its place. Only when that
#                    build is in the module.
#
# Nothing is mounted at all (skip_mount: the headset is exactly as without
# the module, Meta's SystemUX included) when:
#   - $SAFE exists. The adb shell user can create it with no root and no UI:
#       adb shell touch /data/local/tmp/betta-safe
#       adb reboot
#   - $MODDIR/tripped exists: written here after 2 boots in a row that never
#     reached sys.boot_completed, or by service.sh when Betta's SystemUX
#     didn't stay up. It stays until someone deletes it or reinstalls the
#     module, so it can't flip between a bad boot and a good one.
MODDIR=${0%/*}
SAFE=${BETTA_SAFE_FLAG:-/data/local/tmp/betta-safe}
TRIES=$MODDIR/boot_tries
MAX_TRIES=2
TAKEOVER=$MODDIR/system/priv-app/SystemUX
TAKEOVER_XML=$MODDIR/system/etc/permissions/privapp-permissions-betta-systemux.xml

say() { log -t betta_system "$*" 2>/dev/null; echo "$*" >> "$MODDIR/last_boot.log"; }
: > "$MODDIR/last_boot.log"

tries=$(cat "$TRIES" 2>/dev/null)
case "$tries" in ''|*[!0-9]*) tries=0 ;; esac
if [ "$tries" -ge "$MAX_TRIES" ] && [ ! -f "$MODDIR/tripped" ]; then
  echo "$tries boots in a row did not complete" > "$MODDIR/tripped"
fi

mode=$(cat "$MODDIR/mode" 2>/dev/null)
[ "$mode" = betta ] || mode=meta

# The takeover is rebuilt from scratch each boot, or left out.
rm -rf "$TAKEOVER" "$TAKEOVER_XML"
rm -f "$MODDIR/active_mode"

if [ -f "$SAFE" ]; then
  touch "$MODDIR/skip_mount"; echo 0 > "$TRIES"
  say "off: $SAFE exists (Meta's SystemUX, no Betta)"
  exit 0
fi
if [ -f "$MODDIR/tripped" ]; then
  touch "$MODDIR/skip_mount"; echo 0 > "$TRIES"
  say "off: $(cat "$MODDIR/tripped"); delete $MODDIR/tripped to try again"
  exit 0
fi

rm -f "$MODDIR/skip_mount"
echo $((tries + 1)) > "$TRIES"

if [ "$mode" = betta ]; then
  if [ -f "$MODDIR/systemux/SystemUX.apk" ] && [ -f "$MODDIR/systemux/privapp-permissions-betta-systemux.xml" ]; then
    mkdir -p "$TAKEOVER" "${TAKEOVER_XML%/*}"
    touch "$TAKEOVER/.replace"
    cp "$MODDIR/systemux/SystemUX.apk" "$TAKEOVER/SystemUX.apk"
    cp "$MODDIR/systemux/privapp-permissions-betta-systemux.xml" "$TAKEOVER_XML"
    chmod 0755 "$TAKEOVER"; chmod 0644 "$TAKEOVER/SystemUX.apk" "$TAKEOVER_XML"
    # Marks that ART code for Betta's SystemUX may exist (uninstall.sh).
    touch "$MODDIR/took_over"
    echo betta > "$MODDIR/active_mode"
    say "on, betta mode: Meta's SystemUX hidden, Betta's in its place (boot try $((tries + 1)) of $MAX_TRIES)"
    exit 0
  fi
  say "betta mode asked for, but the module has no Betta SystemUX build: meta mode"
fi
echo meta > "$MODDIR/active_mode"
say "on, meta mode: Betta in /system/priv-app, Meta's SystemUX kept (boot try $((tries + 1)) of $MAX_TRIES)"
