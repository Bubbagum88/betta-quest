# Headset check for Betta Home (one install, ~10 minutes)

Foundation first: every row must pass before theme work counts. Write down
pass / fail for each; paste the log lines for any fail.

Logs: `adb logcat -s BettaHome BettaHomeUi ControllerTest` (the Home tags).
Frame time: `adb shell cat /dev/q1track/frametimes` (Monado: present fps, app
and compositor CPU/GPU ms) and the once-a-second `prof` lines in the log.

| # | Check | Pass when |
|---|-------|-----------|
| 1 | Home starts as the HOME app, no crash | Library panel, dock panel under it and controllers visible; no `FATAL` in logcat |
| 2 | Frame rate in Home, idle | `present` 70+ fps (72 target) in `/dev/q1track/frametimes` for 30 s |
| 3 | Frame rate while scrolling the Library | same, no drops under 60 |
| 4 | Pointer click on a Library tile | an app opens; log shows `click down panel 0 (main)` then `click up` |
| 5 | Long-press a tile | the menu card appears (log `app menu card shown`); Open, Pin to dock, Rename, Hide, App info, Uninstall, Close all respond |
| 6 | Dock: tap each of profile, notifications, quick settings, settings | each opens on its own panel with a control bar; tapping it again (or the bar's close) closes it; log `click ... (settings)` etc. |
| 7 | Dock: tap a pinned app | the app opens in a window |
| 8 | Search field | tapping it opens the Home keyboard; typing filters the grid |
| 9 | Open and close 5 windows | no crash, frame rate holds |
| 10 | Controllers | outlines and pointer visible, in front of the panels |

If row 2 fails, run the A/B switches in `docs/HOME-RENDERING.md`
(`persist.betta.home.overlay 0`, `env 0`, `eyescale 70`) and send the `prof`
lines after each.
