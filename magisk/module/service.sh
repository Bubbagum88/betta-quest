#!/system/bin/sh
# Betta system app, after boot:
#  1. Once the boot completes, resets post-fs-data.sh's count of unfinished
#     boots. Waits up to 10 minutes, then gives up (the count stays, which is
#     what an unfinished boot should look like).
#  2. In betta mode: watches the first 10 minutes for crashes of Betta's
#     SystemUX (com.oculus.systemux) or VrShell, and for VrShell refusing
#     Betta's panels on its signature check. 3 of either write tripped, so
#     the NEXT boot brings Meta's SystemUX back. It never reboots by itself.
#  3. In meta mode: deletes what Betta's SystemUX left in the package's data
#     folder, so Meta's SystemUX gets its folder back as it was.
MODDIR=${0%/*}
DATA=${BETTA_SYSTEMUX_DATA:-/data/user/0/com.oculus.systemux}
WATCH=${BETTA_HEALTH_WATCH:-600}
say() { log -t betta_system "$*" 2>/dev/null; echo "$*" >> "$MODDIR/last_boot.log"; }

booted=0
for _ in $(seq 1 120); do
  if [ "$(getprop sys.boot_completed)" = 1 ]; then booted=1; break; fi
  sleep 5
done
[ $booted = 1 ] || exit 0
echo 0 > "$MODDIR/boot_tries"
say "boot completed"

# The safe flag also gives the home back to ShellEnv, if Betta Home had it.
SAFE=${BETTA_SAFE_FLAG:-/data/local/tmp/betta-safe}
if [ -e "$SAFE" ]; then
  sh "$MODDIR/home-slot.sh" rescue >> "$MODDIR/last_boot.log" 2>&1
fi

case "$(cat "$MODDIR/active_mode" 2>/dev/null)" in
  betta)
    # SystemUX isn't a persistent process: VrShell starts it when it binds a
    # panel, which needs the headset awake. So "not running" says nothing (a
    # headset asleep since boot tripped the first test). What does say
    # something is crashing: 3 crashes of com.oculus.systemux, or of VrShell
    # (it aborts when a well-known panel lacks what it needs: the first
    # headset test looped every 3 s on a missing "toast" layer), in the first
    # WATCH seconds after boot trip it.
    #
    # The other way betta mode fails without a crash: VrShell accepts a
    # well-known panel only from a Meta-signed APK (or uid 1000) unless
    # QuestEnhancer's system_server trust hook is loaded. Without it VrShell
    # drops every panel of Betta's SystemUX, the dialog panel included, and retries every
    # ~13 s. That leaves no dock, and Guardian's "confirm play area" prompt
    # (a dialog on that panel) never shows, so the headset stays in Guardian
    # setup (2026-12-05 test; quest1-DECOMP spec 45). 3 refusals trip it too.
    crashes=0; refused=0
    for _ in $(seq 1 $((WATCH / 30))); do
      crashes=$(logcat -b events -d -s am_crash 2>/dev/null | grep -cE 'com\.oculus\.(systemux|vrshell),')
      # No -s tag filter: VrShell's tags carry a prefix ("[SHL] PanelServiceConnection").
      r=$(logcat -d 2>/dev/null | grep -c "Expected APK 'com.oculus.systemux' to be signed with trusted certificate")
      [ "$r" -gt "$refused" ] && refused=$r
      [ "$crashes" -ge 3 ] && break
      [ "$refused" -ge 3 ] && break
      sleep 30
    done
    if [ "$crashes" -ge 3 ]; then
      echo "SystemUX or VrShell crashed $crashes times after boot" > "$MODDIR/tripped"
      say "SystemUX or VrShell crashed $crashes times: Meta's SystemUX comes back at the next reboot"
    elif [ "$refused" -ge 3 ]; then
      echo "VrShell refused Betta's panels $refused times (signature check: QuestEnhancer trust hook not loaded)" > "$MODDIR/tripped"
      say "VrShell refused Betta's panels $refused times (QuestEnhancer trust hook not loaded): Meta's SystemUX comes back at the next reboot"
    else
      say "Betta's SystemUX: $crashes crashes, $refused panel refusals in the first $WATCH s (pid now: $(pidof com.oculus.systemux))"
    fi ;;
  meta)
    # Betta's SystemUX keeps its files under these names only (agreed with
    # the Betta build); Meta's own files are not touched.
    rm -rf "$DATA/app_betta" "$DATA"/shared_prefs/betta_*.xml 2>/dev/null ;;
esac
