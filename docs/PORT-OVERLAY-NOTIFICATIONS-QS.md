# Port checklist: overlay, notifications, toasts, quick settings, pause, profile

Rewrite of Meta's over-game UI and the small system panels into Betta's own
code on `lineage`. Source read: quest1-DECOMP `meta-apps/com.oculus.systemux`
(SystemUX 455910822, firmware v50 `user-49845030443200410`), its jadx Java and
`resources/res` layouts, plus VrShell 455911078 `libshell.so` for the overlay
(spec 42). Behaviour and numbers are copied; no Meta code, names in our
classes, strings, icons or art. Specs: 03, 13, 14, 16, 18, 19, 42, 49, 53, 59.

Status words: **read** = every line of the class read; **rewritten** = its
behaviour is in Betta (file named); **dropped** = left out on purpose (why);
**later** = not read yet. Nothing here has been seen on a headset unless a
row says so; "CI" means it builds and its unit tests pass.

## Quick settings (`panelapp/quicksettings`, 22 files, 7,847 lines)

Betta: `feature-quicksettings/QuickSettingsFeature`, `QsRules` (tested in
`QsRulesTest`), `QsWidgets`; state from `service-quicksettings` (PR 191) and
the root helper. Panel 800 x 500 in Home (`HomeScreens`).

| Stock class | Lines | Status | Where / why |
| --- | --- | --- | --- |
| `quick_settings_view.xml` (layout) | 365 | read, rewritten | `QuickSettingsFeature.createView`: 24 side/bottom padding; header 26 down, 40 tall (headset battery 24 icon + 4 gap; controllers 20 icon, 16 before; date centred; Settings right); large sliders 26 below, 40 tall, 16 apart; tiles 132 tall, 16 apart; toggles 112 x 40, 16 gaps, packed flow (six a row in 752) |
| `QuickSettingsPanelApp` | 407 | read, rewritten | 800 x 500 layer (its `tabletWidth`/`tabletHeight`); Guardian client callbacks feed the Guardian tile (Betta: Monado playspace via helper `get playspace`). Overlay-mode flag hides the passthrough setting: no passthrough tile on Lineage yet |
| `QuickSettingsPanelService` | 34 | read | Panel service entry only; Betta's Home opens the panel by route `systemux://quick_settings` |
| `QuickSettingsView` | 1,539 | read, rewritten | Wiring of each control (below), date tap to date-and-time, Settings button, tooltips (Betta: content descriptions), startup latency log (dropped: telemetry) |
| `QuickSettingsViewModel` | 1,765 | read, rewritten | Volume 0-255 (write rounds, read truncates: `QsRules.volumeIndex/volumeSlider`); brightness 0-99 (`QsRules.brightness*`, Lineage writes Android `screen_brightness` through the helper: headset check); mic, DND (clears `immersive_do_not_disturb` on off), hands in Meta's settings keys (backend); battery colours at 10 / 20 % (`QsRules.batteryLevel`); controller rows hidden when not connected or hands on; date pattern "EEE, MMM d, yyyy" best for the locale; Guardian label by bound type 2/4/5 (`QsRules.guardianLabel`); night-shift 250 ms gate (`QsRules.NightShiftGate`). Telemetry events dropped |
| `util/QuickSettingsButtonUtil` | 1,288 | read, rewritten | Each button's click: mic flip, reset view (`actionReorient` = `host.resetView()`), DND flip, hands flip, night shift (accepted tap acts after 250 ms), Wi-Fi tile -> Wi-Fi settings, Guardian tile -> tracking-off dialog in 3DoF else guardian-adjust dialog (`QsRules.guardianRoute`). Face/eye toggles with their toasts, assistant, bug report, Link/Air Link, captions, fitness overlay, display-mode switch, passthrough tuner: dropped (below) |
| `util/ControllerStateModule` | 172 | read | Controller connection, battery, 3DoF state. Betta: no controller feed on Lineage yet, so controller rows stay hidden as stock does for a disconnected controller |
| `util/HeadsetBatteryTooltipHelper` | 60 | read, rewritten | Headset battery from Android's battery broadcast |
| `util/FitnessTrackerSettingUtil` | 60 | dropped | Fitness overlay (account feature) |
| `QuickSettingsPrivacySidesheet{App,Permission,View}` | 179 | read, later | Per-app "using mic/camera now" side sheet; needs a permission-usage feed Betta doesn't have yet |
| `databinding/*`, `BR`, `R`, `DataBinderMapperImpl` | 2,343 | read | Generated glue. `QuickSettingsViewBindingImpl.executeBindings` was not decompiled by jadx, so the Wi-Fi tile's subtitle text is ours (`QsRules.wifiSubtitle`) |

Dropped tiles, with why: Link / Air Link (PC + account), assistant (cloud),
bug report (Meta upload), face and eye tracking (no Quest 1 hardware), fitness
overlay (account), live captions (cloud), display-mode switch (no Lineage
multi-window command yet), passthrough tuner (no Lineage passthrough yet).

Betta additions kept from the old panel (not in stock), at the end of the
toggle row: Bluetooth and wireless debugging, through the root helper.

Headset checks (quick settings):

1. Open quick settings: one 800 x 500 panel, header / sliders / tiles /
   toggles in that order; capture.
2. Volume slider moves the media volume; volume keys move the slider.
3. Brightness slider: does Android's `screen_brightness` change the Quest 1
   panel on Lineage? (If not, brightness waits on the stream-8 service.)
4. Mic, DND, hands: each toggles and follows a change made elsewhere
   (`su -c am broadcast` commands in docs/SERVICE-QUICKSETTINGS.md).
5. Night display: two quick taps change it once.
6. Guardian tile reads Off / Stationary / Roomscale from Monado's playspace
   and opens the play-area panel.

## Notifications panel

Source: SystemUX `panelapp/notifications` jadx Java plus the
`notification_feed_view` and `notification_feed_item_qds` layouts. Rewritten in
`feature-notifications`: `FeedRules` (pure, 7 tests in `FeedRulesTest`) and
`NotificationsFeature` (the panel).

| Stock class | Status | Betta |
| --- | --- | --- |
| `NotificationManagerSourceHandler` | read, rewritten | Feed keeps the newest 48 (`FeedRules.MAX_FEED`), newest first; anything past 48 is dismissed so the system list matches |
| `NotifAutoGroupHelper` | read, rewritten | Two or more loose notes from one app on one day fold into one group (`AUTO_GROUP_AT`, key `pkg_yyyyMMdd`); notes with a progress bar stay loose |
| `NotifGroupManager`, `NativeNotification` | read, rewritten | App groups use the system group key; the parent is the group summary, else the newest |
| `AbstractVRNotification` (time ago) | read, rewritten | now / Nm / Nh / Yesterday / Nd / Nw / Nmo / date. Stock's month label reused the minute suffix and the week label had a trailing space; Betta fixes both |
| `NotificationFeedView` | read, rewritten | 800x500, 90 top padding, gear button to notification settings, app filter pill with an inline menu |
| `NotificationsFeedListAdapter`, item layout | read, rewritten | Rows min 64 tall, corner 16, seen rows dimmer, 40 icon, title + time, 2-line body or progress bar, "more" menu = the note's actions + Remove; group rows show two slivers and expand with "Show less" |
| `PresetNotificationContextMenuItem` | read, rewritten | Remove is always the last menu item |
| `NotificationSeenState`, `NotificationSeenStateTracker`, feed view / scroll listener seen marking | read, rewritten | `SeenStates` (3 tests): states only move forward (unseen, seen-unread, seen-read, clicked, dismissed); opening the feed reads the top 5 rows and sees the rest; clicked rows are drawn selected; removed ones are forgotten |
| `NotificationsBadgeLiveData` | read, rule rewritten | `NotificationHub.unseenCount()`: listed notifications still unseen. Drawing the badge is the bar's (bar port thread). Stock's count loop itself was not decompiled by jadx; Messenger counts dropped |
| Inspect, phone notifications filter, Messenger/social rows | dropped | Meta-only (internal tools, phone bridge, accounts) |
| Clear all, compact 3-row mode, listener-grant fallback | Betta, kept | Not in stock; kept from Betta's earlier panel |

### Headset check (notifications)

1. `adb shell cmd notification post -S bigtext -t T1 tag1 "one"` then the same
   with `tag2`: the panel shows one group for Shell, which expands on tap.
2. A note with a progress bar stays on its own row with a bar.
3. The "more" button shows Remove last; Remove takes the row away.

## Toasts

Source: SystemUX `panelapp/anytimeui/toast/ToastController` (1,297 lines),
`vrnotifications` toast lanes and named lengths, and the attribute checks
those use. Rewritten in `feature-notifications`: `ToastRules` (lanes,
lengths; 3 tests), `ToastQueue` (two slots, three lines; 8 tests),
`NotificationHub` (one timer per shown toast, hover hold) and `ToastFeature`
(cards).

| Stock class | Status | Betta |
| --- | --- | --- |
| `ToastController` slots and lines | read, rewritten | Primary + overflow slot; safety, critical and normal lines; a toast already shown is updated in place; a line keeps its order behind better lines; normal shows only with both slots empty; safety/critical close a normal primary or a worse overflow, else wait; calls and progress always show (rules in `ToastQueue`'s class comment); one waiting toast drains each time a slot empties; a closed toast is dropped |
| `ToastController` hover | read, rewritten | Hover removes the removal timer; leaving restarts it with the length minus the time since it was shown (stock does not give hover time back) |
| `ToastDisplayPriority` | read, rewritten | Same lanes and numbers. Stock sorts by Meta packages and ids; Betta sorts by Android category: `call` = calling, `err`/`alarm` = safety (Betta's own system alerts post as `err`), `sys` or max importance = critical, a running progress bar = progress |
| `NotificationsDisplayDuration`, display-length lookup | read, rewritten | DEFAULT 5 s, SHORT 3, LONG 7, EXTENDED 15, CALLING 30 from the `aui_notif_duration` extra; INDEFINITE only under stock's test automation, so Betta uses DEFAULT; a call with no name gets 30 s. Stock bug fixed: with no extras it returned 5 (ms) instead of 5000 |
| `ToastLayerView` / toast item look | rewritten from spec 59 | 420-wide layer, cards 368 wide, corner 16, 1C2B33, 40 icon with 12 margin, 20-tall title line, 2-line second line, up to two 40-tall pill buttons on the right, hover/pressed overlays |
| `NotificationSoundManager` | Betta's own, kept | Sound on a new toast only (not on in-place updates); custom loop counts dropped |
| Policies (Messenger locked, already toasted) | partly | "Already toasted" was already in `NotificationRules`; Messenger lock dropped (Meta account) |
| Assistant toasts, telemetry events, queue-malfunction logging | dropped | Meta-only |

### Headset check (toasts)

1. Post three normal notifications quickly: one card at a time, each for 5 s.
2. Post one with category `err` while a normal toast is up: it replaces the
   normal one at once.
3. Hover a toast past 5 s, then move off: it closes at once (stock).
4. `--es aui_notif_duration LONG` on a test notification keeps it for 7 s.

## Still to read (notifications)

| Package | Files | Status |
| --- | --- | --- |
| `panelapp/anytimeui/tablet/notifications` (badge) | 2 (156) | later |
| `notifications` (view, toast config, seen state, data set) | 24 (2,518) | later |
| `vrshell/notifications/INotificationProviderV2` | 1 (220) | read, dropped (see below) |

## Pause panel

Source: SystemUX `panelapp/destinationui/pause` (view 931 lines, view model
532) and the `pause_view` / `contexual_buttons` layouts. Rewritten in
`feature-destination` (`destination_view.xml`, `PauseButtons`).

| Stock class | Status | Betta |
| --- | --- | --- |
| `pause_view` layout | read, rewritten | Left half, 32 margins, from the bottom: two 172-wide 40-tall pill buttons 12 apart (Resume = primary accent, Quit = secondary), 24 above them the contextual row, 24 above that the title (36 sp bold) and its 2-line limit. Right half = stock's roster column, left empty (account-bound) |
| `PauseDestinationView` resume / quit | read, already matched | Stock sends `systemux pauseStateResult resume/quit` then closes; v50 VrShell refuses that word from Betta (spec 46 sec 5.4), so Betta closes the panel to resume and force-stops the app as root to quit (unchanged) |
| `PauseDestinationViewModel` title | read, rewritten | The paused app's label; Betta's own wording when unknown |
| `ContextualButtonsView` (pause: screenshot, record, cast, report) | read, changed | Betta's captures live in its sharing panel, so the row holds stock's 82x68 rectangular Sharing button (corner 16, card on media 344854, 24 glyph + label 4 apart) that opens it. Report is Meta-only |
| Trial time left, background art, roster, invite, party travel dialogs | dropped | Store and account-bound |
| `prelaunch` view (`PrelaunchDestinationView`, view model) | read, rewritten | Same column; a 40 back button 32 from top and start opens the Library; no contextual row; one "Open" button in the secondary slot that sends `systemux resumeDeferredLaunch` then closes the panel (stock sends both; Betta sent only the first). Betta's old Cancel button is gone (stock has none for a ready app) |
| Prelaunch install / purchase / join / invite states, download progress, facepile | dropped | Store and account-bound |

## Profile panel

Source: SystemUX `panelapp/profile` (36 files, 8,292 lines) and its
`anytime_tablet_profile_{view,content_view}` layouts. Rewritten in
`feature-profile` (`ProfileFeature`, `Users`, 3 tests in `UsersTest`).

| Stock class | Status | Betta |
| --- | --- | --- |
| Profile view layout | read, rewritten | 800x500; right 340 = avatar column (Betta draws the initial, no avatar service); 120 picture + 24 sp name top left with 24 margins; action row 24 under the 229 guideline |
| `MultiUserHelper` | read, rewritten | Switch-user button top right (16 down, 24 in). Stock: shown when multi-user is on, opens Meta's user switcher or a dialog to Accounts. Betta: shown when `pm list users` has more than one user; picks one from an inline menu and runs `am switch-user` (root) |
| Edit view | read, rewritten | Header centred 26 down, 40 back button at 16/16, primary Save top right (16/24), 404-wide field. Edits the local name only |
| `ProfileViewModel` follow/friends/presence/bio/linked accounts, upsell, follow requests, social bundle | dropped | Meta account features |
| Account settings button | Betta, kept | Only where Meta's shell is present (stock mode) |

## Over-game overlay

Source: VrShell v50 `libshell.so` (Ghidra C in quest1-DECOMP
`meta-apps/com.oculus.vrshell/native/libshell/part002.c`), the overlay flow
controller's functions at 002e8324 (reset), 002e8418 (broadcast routing),
002e8638 (intent routing), 002e876c (frame), 002e89b8 (home button),
002e8b0c (primary package), 002e8c44 (resume request), and the Guardian and
keyboard flows' URI checks (002e7a68, 002e9218). Spec 42 has the overview.
Rewritten in `core/OverlayFlowController` (9 tests). These addresses are not
in the VrShell native port's in-scope list (docs/vrshell-native-port).

| Stock piece | Status | Betta |
| --- | --- | --- |
| Current flow | read, rewritten | One current flow; a new one ends the old one (Betta's first version kept a set) |
| Broadcast / intent routing | read, rewritten | Guardian, launch and similar requests go to Guardian first, then keyboard, then desktop; desktop plays an "appear" cue when it wasn't up. Dialog broadcasts aren't routed here. Notification and other broadcast kinds go to other controllers (not ported here) |
| Home button | read, rewritten | Unless Guardian is current, resets and plays a "dismiss" cue. Stock checks one more frame-state flag that wasn't identified |
| Primary package change | read, rewritten | A different non-system app resets the overlay (immersive vs not are separate reasons) unless the change is silent, then becomes the primary package; every reset forgets it first |
| Reset reasons | read, partly | Numbers 1, 4, 6, 7 seen in the code; their names sit in a string table not in the decompile, so Betta names them by use |
| Frame loop, compositor submit, keyboard draggable mode | not here | xr-home / compositor work (spec 42 sections 1, 4, 6) |
| Assistant flow, analytics | dropped | Meta-only |

## Power dialog — found, not SystemUX

The power-off / restart dialog is not in SystemUX or VrShell. It comes from
`system_server`: `ShutdownThread` asks Meta's `SystemUIRenderService` for a
renderer of type RESTART_SHUTDOWN (answers RESTART, SHUTDOWN, CANCEL) and
falls back to Meta's native-drawn `VrAlertDialog` (Shut down / Restart / No)
when no renderer is registered; on v50 no decompiled app registers one
(quest1-DECOMP `research/meta-os/specs/interfaces/framework-services-jar.md`
and `framework-system-services.md` section 31). On Lineage the long-press
goes to AOSP's own power menu instead. Drawing it in VR is framework /
system-dialog work (stream 6, feature-dialogs), so it is out of this
checklist.

No SystemUX Java class for a power menu was found by name; to be located in
VrShell or `com.oculus.systemactivities` before porting.

## Notification provider binder — read, dropped

Stock SystemUX does not listen to Android notifications itself. It binds
VrShell's provider (action `com.oculus.vrshell.notifications.aidl.V2PROVIDER`,
package `com.oculus.vrshell`, spec 46) from one process-wide data set object,
and asks it for all keys, one notification by key, cancel by key, and
"toast status" (key, status word, flag) so VrShell knows a toast was shown or
hovered. On connect it tells every registered listener the data set changed;
on disconnect it only drops the binder (no rebind, listeners not told). The
badge, the toast controller, the notifications panel and the broadcast
receiver are its four users.

Betta has no separate shell process to ask: `NotificationHub` is fed by
Android's `NotificationListenerService` inside Betta, and the panel, toasts
and badge read it directly, so the binder, the data set object and the toast
status call are dropped. Toast timing and hover that stock reported over
`updateToastStatus` live in `NotificationHub` (per-key timers, hover hold).
Stock's silent loss of the provider on disconnect has no counterpart: the
listener service reconnects through Android.

## Toast click and menu-button focus — rewritten

Read: the toast layer's click handler, the toast controller's focus calls and
CTA route, the attribute checker's persist test, the VR extras reader and the
"persist by default" helper.

- A toast click fires the content intent, else the first action's intent,
  else nothing (`ToastRules.clickTarget`, used by `NotificationHub.open`).
  Betta fired only the content intent before.
- When the shell takes focus over an app while toasts show (stock: the menu
  button), every shown toast's time starts again from then; when focus goes
  back each runs out from there. The primary toast then opens the
  notifications panel when it stays in the feed and has something to click
  (`ToastRules.staysInFeed`, `focusOpensFeed`,
  `NotificationHub.shellFocusChanged`). Stays in feed: extra
  `vrshell_aui_persist` if set, else the VR extras' feed request, else the
  "persist by default" setting (on for Lineage: Android keeps notifications
  until cancelled). Dropped: the Messenger, chats, people and communicator
  routes (account features).
- Not wired yet: nothing in Lineage Home reports "shell focused over an app";
  the overlay work calls `shellFocusChanged` once it has that signal.

## Toast action countdown — rewritten

Read: the notification view's action button builder and countdown button
(the method that picks which actions get buttons was not decompiled by jadx,
so Betta keeps its own: up to two actions without a typed reply).

An action whose extras carry `count_down_duration` (a toast length name; any
case; unknown or INDEFINITE = DEFAULT) gets a countdown: the button fills with
the accent as its time runs, then clicks itself. Clicking the toast stops its
countdowns (`ToastRules.countdownMs`, `countdownPercent`, `ToastFeature`).
Stock draws action buttons as round icon buttons with the title as a tooltip;
Betta keeps text pills until icons can be loaded from the sender's package.

Dropped from the package: the phone app icon download (phone notification
mirroring, an account feature), the user agent and HTTP client helpers, feed
logging, and the shell's own notification sender (Betta posts through
Android's NotificationManager).

