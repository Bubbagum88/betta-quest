# System keyboard backend (`service-ime`)

Stream 5 of the Meta rewrite plan: the input-method half of stock's system
keyboard (spec 30). Betta's own Android input method draws nothing. It asks a
keyboard sink (`core.services.Keyboard`) to open a keyboard for the field,
and it types what that keyboard submits. The keyboard panel's look belongs to
the Home stream. It hasn't been checked on a headset yet.

## Source

quest1-DECOMP spec 30, read from VrShell 455911078 (the manifest, the
`keyboardv2` panel app, its input method service and the panel helper),
firmware v50 `user-49845030443200410`. The keyboard's drawing and
composition library (`libvrshellkeyboardv2.so`) was not read.

## Stock's rules, as Betta keeps them

- **Field to keyboard terms** (`ImeRules`): `InputType` is `TEXT_DEFAULT`,
  `EMAIL_DEFAULT`, `PASSWORD` (every password variation, number passwords
  too), `NUMBER_DEFAULT` or `PHONE_DEFAULT`. `ActionType` is the field's IME
  action (`GO`, `SEARCH`, `SEND`, `NEXT`, `DONE`, defaulting to `DONE`), and
  multi-line text is `NEWLINE`. Type-ahead is off when the field says "no
  suggestions".
- **`submit(action, text)`** with stock's three actions:
  - `TEXT` commits the text, `COMPOSE` sets it as composing text.
  - `COMMAND BACKSPACE` deletes the selection if there is one. Otherwise it
    deletes the character before the cursor (apps declaring
    `oculus.software.overlay_keyboard`) or sends a delete key press (other
    apps).
  - `COMMAND ACTION_KEY`: for go, search, send and done it hides the keyboard,
    then runs the field's action. For newline it types a line break. For next
    it does nothing.
  - `COMMAND NEXT` runs the field's "next" action.
- Each field gets a new `Cookie`. The keyboard is opened on start-input and
  closed on finish-input.

The two `ACTION_KEY` cases (newline, next) are our reading of the spec's
"then the field's default action runs (except for next)". The body that does
it was not decompiled line by line.

## Betta's changes

- No broadcast to VrShell: there is none on Lineage. The request goes to
  whatever registered `Keyboard.addSink` (Home's keyboard panel, once it
  adopts the contract). With no sink, the log says `no keyboard panel
  registered` and nothing opens.
- Dropped: dictation, transcription, the remote (phone) keyboard, type-ahead
  from Meta's text service, analytics.
- Not yet: the physical-keyboard switch, languages (the layouts belong to the
  panel), and Japanese/Korean composition.

## Turning it on (headset check)

Android binds an input method only after it is enabled and selected. Log tag
`BettaIme`.

```
cd E:\Projects\quest1-root-project\tools\platform-tools
.\adb shell ime list -a -s
.\adb shell ime enable io.github.bubbagum88.betta/io.github.bubbagum88.questshell.service.ime.BettaInputMethod
.\adb shell ime set io.github.bubbagum88.betta/io.github.bubbagum88.questshell.service.ime.BettaInputMethod
.\adb logcat -c
```

Then tap a text field in any 2D app (for example Settings search) and run:

```
cd E:\Projects\quest1-root-project\tools\platform-tools
.\adb logcat -d -s BettaIme
```

It passes when it shows `open Cookie 1 InputType TEXT_DEFAULT ActionType
SEARCH ...` when the field is tapped and `close Cookie 1` when it is left.
Until Home's keyboard panel registers as a sink, nothing appears on screen.
To go back to the previous keyboard, run `.\adb shell ime reset`.
