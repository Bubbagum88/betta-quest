#!/system/bin/sh
# Betta Home in Android's HOME slot (VrShell rewrite plan, step 6a).
# Meta's home today is ShellEnv (spec 32). This switches the preferred home
# between ShellEnv and Betta Home, and back. It writes no files.
#
#   su -c 'sh home-slot.sh status'   which home Android picks, and the candidates
#   su -c 'sh home-slot.sh on'       Betta Home becomes the home
#   su -c 'sh home-slot.sh off'      ShellEnv is the home again
#   sh home-slot.sh rescue           "off", only if Betta Home is the home now
#
# Undo with no root and no UI (from a PC):
#   adb shell pm disable io.github.bubbagum88.betta/io.github.bubbagum88.questshell.HomeSlot
# (with Betta's HOME entry gone, Android goes back to ShellEnv), or uninstall
# Betta. The module's safe flag (/data/local/tmp/betta-safe) also runs "off"
# at the next boot.
#
# "on" turns Betta's HOME entry on and makes it the preferred home in one
# step, so Android never shows its home chooser (which can't be seen in VR).
# If Android doesn't then pick Betta Home, it undoes itself.
BETTA=io.github.bubbagum88.betta
SLOT=$BETTA/io.github.bubbagum88.questshell.HomeSlot
STOCK=${BETTA_STOCK_HOME:-com.oculus.shellenv/com.oculus.shellenv.ShellEnvActivity}

# The component Android starts for HOME, written out in full (the shell
# command may print the short form, pkg/.Class).
home() {
  c=$(cmd package resolve-activity --brief -a android.intent.action.MAIN \
      -c android.intent.category.HOME 2>/dev/null | tail -n 1)
  case "$c" in */.*) echo "${c%%/*}/${c%%/*}${c#*/}" ;; *) echo "$c" ;; esac
}
say() { echo "$*"; log -t betta_home_slot "$*" 2>/dev/null; }

off() {
  cmd package set-home-activity "$STOCK" >/dev/null 2>&1
  pm disable "$SLOT" >/dev/null 2>&1
  now=$(home)
  if [ "$now" = "$STOCK" ]; then say "home: ShellEnv ($STOCK)"; return 0; fi
  say "home is $now, not ShellEnv"; return 1
}

case "${1:-status}" in
  status)
    echo "home: $(home)"
    echo "candidates:"
    cmd package query-activities --brief -a android.intent.action.MAIN \
        -c android.intent.category.HOME 2>/dev/null | grep / ;;
  on)
    if ! pm path "$BETTA" >/dev/null 2>&1; then say "Betta isn't installed"; exit 1; fi
    if ! pm path "${STOCK%%/*}" >/dev/null 2>&1; then
      say "ShellEnv (${STOCK%%/*}) isn't installed: no way back, not switching"; exit 1
    fi
    pm enable "$SLOT" >/dev/null 2>&1
    cmd package set-home-activity "$SLOT" >/dev/null 2>&1
    now=$(home)
    if [ "$now" = "$SLOT" ]; then
      say "home: Betta Home ($SLOT). Undo: sh home-slot.sh off"
    else
      say "Android picked $now, not Betta Home: undoing"; off; exit 1
    fi ;;
  off) off || exit 1 ;;
  rescue) [ "$(home)" = "$SLOT" ] || exit 0; off || exit 1 ;;
  *) echo "usage: sh home-slot.sh status|on|off|rescue"; exit 2 ;;
esac
