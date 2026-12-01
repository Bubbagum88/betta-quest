#!/system/bin/sh
# Betta system app: once the boot completes, resets post-fs-data.sh's count
# of unfinished boots. Waits up to 10 minutes, then gives up (the count stays,
# which is what an unfinished boot should look like).
MODDIR=${0%/*}
for _ in $(seq 1 120); do
  if [ "$(getprop sys.boot_completed)" = 1 ]; then
    echo 0 > "$MODDIR/boot_tries"
    log -t betta_system "boot completed" 2>/dev/null
    exit 0
  fi
  sleep 5
done
