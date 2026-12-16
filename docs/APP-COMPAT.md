# App compatibility: one contract on stock and on Betta

Goal (isaac, 2026-12-15): apps behave the same on Meta's stock system and on
Betta, with no per-app fixes. So Betta keeps **the contract apps can see** and
changes only what is behind it.

Sources: quest1-DECOMP specs 11, 29, 32, 33, 43, 46 and 47 (firmware build
`user-49845030443200410`, v50; app versionCodes in that repo's
`tracker/versions.csv`). Everything below marked *read* comes from those specs'
Java and native reading. **Nothing here was tried on a headset**, and no app was
tested against it. Identifiers are written as the specs give them.

## 1. How the stock system hosts a 2D app (read)

1. Whenever any app starts a 2D activity, the framework asks a bound service
   (action `com.oculus.Vr2dDisplayResolverService`, bind permission
   `com.oculus.permission.BIND_VR2D_DISPLAY_RESOLVER_SERVICE`) which virtual
   display it goes on (specs 29, 46).
2. The answer is one of three: the display of a panel activity the shell already
   placed (identifier `com.oculus.vrshell.panel_activity.launch`); a re-route
   as a panel launch when the component is a valid panel app (spec 11); or, for
   anything else, a launch of the desktop with the target
   `vrdesktop://<package>/<class>?displayCallbackId=<id>&isUiAutomatorTest=<bool>`.
   The shell then creates the window and answers the framework through the
   callback id (that last step: *not read*).
3. The display itself is made by a framework service (`vrdesktop`): public,
   secure, own content only, destroy content on removal, soft keyboard on, the
   activity started as a new task as the system, events injected with the
   display id, pause and resume, resize, and finish when the owner dies
   (spec 33 section 4). Only uid 1000 or Meta-signed callers may use it.
4. The shell draws that display as a panel layer on a cylinder measured in
   pixels (spec 47); a second, native path hosts panel apps (spec 43).

## 2. What an app can see, and what Betta does with it

| App-visible thing | Stock behaviour | Betta today | Gap |
| --- | --- | --- | --- |
| VR or 2D: launcher activity with category `com.oculus.intent.category.VR` (specs 32, 46) | a VR app takes the headset itself | Home leaves it alone (`isVrApp`) and `PanelHostService` answers -1 | Meta's resolver may use other signals; **not read** |
| Starting size: the activity's default width and height, else 800x500, times the render scale (spec 11, panel-activity path) | the window opens at that size | now honoured; was a fixed 1024x640 (PR after 107) | the 2D-window path's own rule is **not read**; this assumes it matches |
| `com.oculus.vrshell.supports_free_resizing` (default true), `free_resizing_limits` (four ints, clamped 320..1600 by 500..960) | the user can resize within limits | honoured (PR 107) | none known |
| `com.oculus.vrshell.initial_cooperative_state` | exclusive / cooperative / immersive | ignored | gap |
| `supports_multi_instance`, `supports_ime_composition`, `supports_loading_state`, `loading_state_size`, `supports_layers`, `layer_definition`, `required_panel_surfaces`, `is_default_service` | panel apps (spec 11) | ignored | gap; they matter for panel apps, not plain 2D apps |
| Panel apps: an exported service with action `com.oculus.vrshell.SHELL_MAIN`, or an activity with `SHELL_MAIN` + `LAUNCHER` and meta-data `com.oculus.vrshell.panel_activity` = `panel` or `reprojected` (spec 11) | opened as a panel, not a 2D window | **not supported**: they open as plain windows. A `reprojected` activity is drawn by Android like any window, so it is usable already; what is missing is the handshake (launch identifier `com.oculus.vrshell.panel_activity.launch`, extra `panelMessengerBundle`, message 0 back, message 2 with a socket and surfaces). Panel *services* and `panel` activities need the panel socket, whose wire format is partly known (spec 17) but not what an app-side library expects | gap, but smaller than first thought: spec 11 found no app on the v50 image that uses the activity form, and services are SystemUX's own. Real third-party demand is unknown |
| `systemux://...` links and the shell launch broadcast (`com.oculus.vrshell.intent.action.LAUNCH` / `OVERLAY`, extras `intent_data`, `intent_pkg`, `uri`) (specs 29, 44, 46) | routes to shell screens, dialogs, apps | Betta has the routing logic (`ShellRouter`) but no receiver for that broadcast on a build without VrShell | gap |
| Screen orientation, aspect, `supportedDevices` | **not read** in the specs | nothing | unknown |
| Soft keyboard on the app's display | on | via Home's keyboard panel, text injected with the display id | the stock keyboard is a different component (spec 30); typing works, look differs |
| Resizing after launch (display resize) | display metrics change, panel layer resizes | window resize makes a new swapchain and resizes the virtual display | none known |
| Pause and resume when hidden | display's activities paused | not done | gap |
| Finish when the owner dies | yes | Betta's displays are released with Home, which ends their tasks | for framework-launched windows only; untested |
| Secure content (DRM, password fields) | secure layer; sampled only by the shell | display is not secure, because Betta cannot hold the permission | secure content is blank or exposed (spec 33) |

## 3. The shape of Betta's side

The service in PR 94 plays the part of the display resolver: the framework asks
before a 2D activity starts and gets a display id or "open it normally". Differences
from stock, on purpose:

- The framework patch (`docs/framework/`) now binds Betta's
  `DisplayResolverService` by Meta's own action and speaks the wire contract in
  quest1-DECOMP spec 55, so Meta's resolver clients and ours are the same
  protocol. Implicit starts are resolved to a component first and then asked
  about like explicit ones (isaac wants every app); the resolve call is untested.

## 4. What this means for "no per-app fixes"

An app that works on stock because of the items marked "none known" should work
the same on Betta. An app that depends on a gap will not: first panel apps
(`SHELL_MAIN`), then anything that reads the shell broadcast, then secure content.
Closing those in this order is the list of work, not a promise that it is enough;
the only real test is a set of apps run on both systems, which nobody has done.

## 5. Next steps, in order

1. Panel-app detection in `PanelHostService`: for a `SHELL_MAIN` panel service
   or `panel_activity` activity, answer -1 and let Betta open it as a panel
   (needs a spec 11 pass over how Betta binds panel services; Betta already has
   `PanelService` classes).
2. A receiver for the shell launch broadcast, feeding the existing `ShellRouter`.
3. Pause and resume of a window's display when it is not in front.
4. A test list: pick ten 2D apps and three panel-style apps, run each on stock and
   on Betta, and compare size, input and keyboard.
