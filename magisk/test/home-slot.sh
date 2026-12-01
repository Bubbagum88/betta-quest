#!/bin/sh
# Tests magisk/module/home-slot.sh on a PC with stub `cmd` and `pm` that
# model Android's HOME choice: the preferred home if its entry is enabled,
# else ShellEnv. Run: sh magisk/test/home-slot.sh
set -u
HERE=$(cd "$(dirname "$0")" && pwd)
S=$HERE/../module/home-slot.sh
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
B=$T/bin; mkdir -p "$B"
fail=0
check() { if eval "$2"; then echo "PASS $1"; else echo "FAIL $1"; fail=1; fi; }
SLOT=io.github.bubbagum88.betta/io.github.bubbagum88.questshell.HomeSlot

# State: $T/enabled (slot on), $T/preferred, $T/installed (packages),
# $T/refuse (set-home-activity does nothing), $T/calls (every change).
cat > "$B/cmd" <<'X'
#!/bin/sh
shift   # "package"
case "$1" in
  set-home-activity) echo "set-home $2" >> "$ST/calls"
    [ -e "$ST/refuse" ] || echo "$2" > "$ST/preferred" ;;
  resolve-activity) echo "priority=0 preferredOrder=0 match=0x108000 specificIndex=-1 isDefault=true"
    p=$(cat "$ST/preferred" 2>/dev/null)
    if [ "$p" = "$SLOT" ] && [ -e "$ST/enabled" ]; then echo "$SLOT"
    else echo "com.oculus.shellenv/.ShellEnvActivity"; fi ;;
  query-activities) echo "com.oculus.shellenv/.ShellEnvActivity"
    [ -e "$ST/enabled" ] && echo "$SLOT" ;;
esac
X
cat > "$B/pm" <<'X'
#!/bin/sh
case "$1" in
  path) grep -qx "$2" "$ST/installed" ;;
  enable) echo "enable $2" >> "$ST/calls"; touch "$ST/enabled" ;;
  disable) echo "disable $2" >> "$ST/calls"; rm -f "$ST/enabled" ;;
esac
X
printf '#!/bin/sh\nexit 0\n' > "$B/log"
chmod +x "$B"/*
export PATH="$B:$PATH" ST=$T SLOT

fresh() { rm -f "$T/enabled" "$T/preferred" "$T/refuse" "$T/calls"
  printf 'io.github.bubbagum88.betta\ncom.oculus.shellenv\n' > "$T/installed"; }
run() { sh "$S" "$@" > "$T/out" 2>&1; echo $? > "$T/rc"; }

fresh; run status
check "status names ShellEnv in full" 'grep -qx "home: com.oculus.shellenv/com.oculus.shellenv.ShellEnvActivity" "$T/out"'

fresh; run on
check "on: Betta Home is the home" '[ "$(cat "$T/rc")" = 0 ] && grep -q "home: Betta Home" "$T/out"'
check "on: entry enabled, then preferred" '[ "$(head -n 1 "$T/calls")" = "enable $SLOT" ] && sed -n 2p "$T/calls" | grep -qx "set-home $SLOT"'
run status
check "status lists both candidates" 'grep -q HomeSlot "$T/out" && grep -q ShellEnvActivity "$T/out"'

run off
check "off: ShellEnv again, entry disabled" '[ "$(cat "$T/rc")" = 0 ] && [ ! -e "$T/enabled" ] && grep -q "home: ShellEnv" "$T/out"'

fresh; touch "$T/refuse"; run on
check "on refused by Android: undone, fails" '[ "$(cat "$T/rc")" = 1 ] && [ ! -e "$T/enabled" ]'

fresh; echo io.github.bubbagum88.betta > "$T/installed"; run on
check "no ShellEnv: refuses, changes nothing" '[ "$(cat "$T/rc")" = 1 ] && [ ! -e "$T/calls" ]'
fresh; echo com.oculus.shellenv > "$T/installed"; run on
check "no Betta: refuses, changes nothing" '[ "$(cat "$T/rc")" = 1 ] && [ ! -e "$T/calls" ]'

fresh; run rescue
check "rescue with ShellEnv home: changes nothing" '[ "$(cat "$T/rc")" = 0 ] && [ ! -e "$T/calls" ]'
fresh; run on; rm -f "$T/calls"; run rescue
check "rescue with Betta home: back to ShellEnv" '[ ! -e "$T/enabled" ] && grep -q "set-home com.oculus.shellenv" "$T/calls"'

fresh; run on; pm disable "$SLOT"; run status
check "no-root undo (pm disable) gives ShellEnv" 'grep -q "home: com.oculus.shellenv/com.oculus.shellenv.ShellEnvActivity" "$T/out"'

[ $fail = 0 ] && echo "RESULT: all passed" || echo "RESULT: FAILED"
exit $fail
