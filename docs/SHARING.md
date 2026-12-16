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
There is no Horizon, so the tiles say "No capture service on this headset
yet". Before this change they wrongly reported success, because
`startService` returns null rather than throwing. The Recent grid works
anywhere there are captures. Capture on Lineage needs the compositor's frames
(the Monado thread).

## Headset check (Lineage, root)
```
cd E:\Projects\quest1-root-project\tools\platform-tools
.\adb -s 1PASH9A44Q9415 shell "su -c 'am broadcast -a com.oculus.vrshell.intent.action.LAUNCH -n io.github.bubbagum88.betta/io.github.bubbagum88.questshell.ShellLaunchReceiver -d systemux://sharing'"
```
