#!/system/bin/sh
# Betta system app, after boot:
#  1. Once the boot completes, resets post-fs-data.sh's count of unfinished
#     boots. Waits up to 10 minutes, then gives up (the count stays, which is
#     what an unfinished boot should look like).
#  2. In betta mode: checks that Betta's SystemUX (process com.oculus.systemux)
#     is running and not restarting. If not, writes tripped, so the NEXT boot
#     brings Meta's SystemUX back. It never reboots by itself.
#  3. In meta mode: deletes what Betta's SystemUX left in the package's data
#     folder, so Meta's SystemUX gets its folder back as it was.
MODDIR=${0%/*}
DATA=${BETTA_SYSTEMUX_DATA:-/data/user/0/com.oculus.systemux}
WAIT=${BETTA_HEALTH_WAIT:-60}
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
    sleep "$WAIT"; p1=$(pidof com.oculus.systemux)
    sleep 30;      p2=$(pidof com.oculus.systemux)
    if [ -z "$p1" ] || [ -z "$p2" ] || [ "$p1" != "$p2" ]; then
      echo "Betta's SystemUX did not stay up (pids '$p1' then '$p2')" > "$MODDIR/tripped"
      say "Betta's SystemUX not stable: Meta's SystemUX comes back at the next reboot"
    else
      say "Betta's SystemUX running (pid $p2)"
    fi ;;
  meta)
    # Betta's SystemUX keeps its files under these names only (agreed with
    # the Betta build); Meta's own files are not touched.
    rm -rf "$DATA/app_betta" "$DATA"/shared_prefs/betta_*.xml 2>/dev/null ;;
esac
