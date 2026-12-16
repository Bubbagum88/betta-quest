# Sharing panel

Spec 22, arranged like the v50 sharing panel. Sizes and arrangement were read
from quest1-DECOMP (SystemUX v50 sharing layout and `dimens.xml`). The code is
our own, and glyphs stand in for stock's icons.

- 24 dp padding and a bold centred title.
- A row of action tiles, 84 dp tall and 16 dp apart: Cast, Photo, Video.
  Stock's livestream tile is dropped, because it needs a Meta account.
- "Recent": a 4 x 2 grid of the newest captures, 176 x 138 dp with 16 dp gaps
  and 8 dp corners, read from MediaStore under `/Oculus/Screenshots/` and
  `/Oculus/VideoShots/`. Tap to open.

**Stock build:** the tiles ask Horizon's media service (spec 22, spec 54).

**Lineage:** Home opens the panel for `systemux://sharing` (800 x 560 px).
There is no Horizon, so Photo and Video use a root screen grab through
Betta's root helper instead (isaac's choice, 12-16, "screen grab for now"):

- Photo: `capture photo` runs `screencap -p` into
  `/sdcard/Oculus/Screenshots/Betta_YYYYMMDD-HHMMSS.png`.
- Video: `capture video start` runs `screenrecord --bit-rate 20000000` into
  `/sdcard/Oculus/VideoShots/Betta_YYYYMMDD-HHMMSS.mp4` in its own session
  (`setsid`), so it outlives the helper. `capture video stop` sends it
  SIGINT (screenrecord's own "finish the file") and waits up to 5 s.
  Android 10 ends a recording by itself at 3 minutes; the button reads the
  real state back (`get capture`) after each tap.
- Each file is media-scanned, so it shows in Recent at once.
- Paths come only from `core/ScreenGrab.java` (unit-tested), never from the
  app side of the socket.

What it saves is the display as scanned out: both eyes side by side,
lens-warped, and possibly upside down. A clean single-eye capture needs the
compositor (Monado's mirror blit), not done yet. Cast still says "No capture
service on this headset yet". The stock build is unchanged: when Horizon is
installed, the tiles still ask Horizon.

Not yet tried on a headset: whether Lineage's root service lets the helper's
`setsid` child keep running after the helper exits, and how screenrecord
behaves on this display.

## Headset check (Lineage, root)
```
cd E:\Projects\quest1-root-project\tools\platform-tools
.\adb -s 1PASH9A44Q9415 shell "su -c 'am broadcast -a com.oculus.vrshell.intent.action.LAUNCH -n io.github.bubbagum88.betta/io.github.bubbagum88.questshell.ShellLaunchReceiver -d systemux://sharing'"
```

## Headset check: screen grab (Lineage, root)
Open Sharing (command above), tap Photo, then Video, wait 10 s, tap Stop. Then:
```
cd E:\Projects\quest1-root-project\tools\platform-tools
.\adb -s 1PASH9A44Q9415 shell "ls -l /sdcard/Oculus/Screenshots /sdcard/Oculus/VideoShots; pidof screenrecord"
.\adb -s 1PASH9A44Q9415 logcat -d -t 300 | Select-String "screencap|screenrecord|betta"
```
Expected: one new `Betta_*.png` and one `Betta_*.mp4`, no screenrecord left
running, and both in the panel's Recent grid.
