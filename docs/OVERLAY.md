# The over-game overlay: modules and how they fit

Specs: quest1-DECOMP 42 (overlay), 45, 52 and 56 (Guardian), 19 and 53 (pause
panel). What each part does, where it lives, and what is checked. Nothing here
has been run on a headset; "tested" means unit tests or the CI build only.

## Parts

| Part | Where | What it does | Checked |
| --- | --- | --- | --- |
| `OverlayFlow` | `core` | The kinds of thing the overlay shows (OS dialog, exclusive dialog, keyboard, Guardian, desktop, non-modal) and whether each takes input focus. Only exclusive dialog (takes) and non-modal (does not) are from the spec; the rest are inferred | unit |
| `OverlayFlowController` | `core` | Turns flows on and off, holds input focus while any focus-taking flow is on and tells a listener only when it changes, remembers the last non-system app, drives the Guardian flow from a state word | unit |
| `GuardianState` | `core` | The state bits of spec 45 and the rule for when the user must act | unit |
| Overlay session | `xr-home` (`home.c`) | With intent extra `io.github.bubbagum88.betta.OVERLAY`, Home creates an `XR_EXTX_overlay` session (z-order 1000, main is 0), draws no room, submits only panels and the lasers layer, tracks the main session's visibility. Fails setup if the runtime lacks the extension | CI build |
| Pause panel | `feature-destination` | Resume, Quit, Sharing in the v50 arrangement (spec 53). Resume closes the panel; Quit stops the app as root, then closes it | CI build |
| Cast to browser | `feature-sharing` | `startService` to Horizon's media service with `message_type` (spec 54) | unit |

## How a launch is meant to go (not built end to end)

1. The system button reaches Betta (spec 35, hand-off not built).
2. Betta starts Home with the overlay extra over the running app.
3. The flow controller activates the pause flow; focus goes to the overlay while
   a focus-taking flow is on, and back to the app when it ends.
4. Guardian's wake-up broadcast (spec 45) sets the Guardian flow once the state
   can be read (spec 56 lists what is still unread).

## Not built / blocked

- The overlay activity that sets the extra, and its task and display placement
  over a running app. Needs a headset.
- Wiring `OverlayFlowController` to a host and to the compositor's focus events.
- Reading the real Guardian state: type ids and body encoding unread (spec 56).
- Casting to a TV; Meta's caller-identity extra for any Horizon request.

## First headset checks

1. Launch Home with the overlay extra while an app runs: does it composite over
   the app, and what does the main-session visibility event report?
2. Tap Resume and Quit on the pause panel and confirm the app resumes or stops.
3. "Cast to browser": does Horizon start a stream, or refuse the call?
