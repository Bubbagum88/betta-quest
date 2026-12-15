# Working rules for agents (and anyone) changing Betta

Betta replaces Meta's SystemUX on real headsets. A wrong claim or a red main
costs testers an evening. These rules exist because each one was broken once.

## Before you open a PR

- **CI is green on your branch.** Never ask for a merge while a check is red,
  and never merge one. If main is already red, fixing it comes first.
- **Say what was tested where.** Every PR body fills the template's
  "Tested" section: on a headset (which one, firmware, build), on a PC
  (unit tests, `magisk/test/*.sh`), or not at all. Compiling is not testing.
- **Root cause, not workaround.** Say what was wrong and how you know (a log
  line, a test that failed before the fix). No skipped code paths, no
  sleeps or retries that hide a race, no fixed buffer sizes as a fix.
- **One concern per PR**, small enough to read in one sitting.
- **A test with each fix** wherever one can run without a headset, so the
  same bug fails CI if it comes back.

## Clean room

Feature code is written from the behaviour specs in
[quest1-DECOMP `research/shell/specs/`](https://github.com/Bubbagum88/quest1-DECOMP/tree/main/research/shell/specs).
A code PR cites the spec number it implements, never the decompile. No Meta
code, binaries, class or method names, or string resources; only the
identifiers interop needs (intent actions, extra keys, command words), as the
spec gives them. If a spec is missing or wrong, fix the spec first, in its
own PR.

## Builds and releases

- Build like CI: `gradle testDebugUnitTest :app:assembleDebug :xr-probe:assembleDebug`,
  then `sh magisk/test/run.sh` and `sh magisk/test/home-slot.sh`.
- Uninstalling Betta or its Magisk module must leave Meta's SystemUX working
  and nothing of Betta behind.
- Releases follow `RELEASING.md` (headset smoke test, notes that say what was
  and wasn't headset-tested, credits).
