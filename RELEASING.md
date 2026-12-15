# Releasing Betta

Betta can replace SystemUX on a real headset, so a release that was only
compiled is not ready. Do these in order; a release that skips one says so
in its notes.

1. **CI is green on the commit you are releasing**
   (`testDebugUnitTest`, both APKs, `magisk/test/run.sh`, `magisk/test/home-slot.sh`).
2. **Smoke test on a headset** with the exact CI artifact you will publish:
   - Betta app: install over the previous build, open it as a 2D window and
     as a VrShell panel, confirm pins survive.
   - Betta System (testers only): flash the module, reboot once, confirm the
     system UI comes up; then confirm the no-UI rollback restores Meta's SystemUX.
   - Collect `adb logcat -d` and read it for crashes.
   - `tools/smoke-test.ps1` does the install, launch, liveness and crash-grep
     parts for the Betta app (**not yet run on a headset**; it does not replace
     looking at the headset, and it does not cover the Betta System module).
3. **Release notes** say, per change: tested on a headset (model, firmware),
   tested on a PC only, or not tested. Don't call anything working that was only built.
4. **Which key signed it** (CI prints the SHA-256): the notes say so, since
   installing over a build signed with another key fails.
5. **Credits**: contributors (Anonymous941 and others) and borrowed code
   (Lightning Launcher parts) by name.
6. isaac publishes the release on GitHub.
