# Milestone 5 completion

The user approved finishing tasks 25–27 from the existing Android implementation plan after the development review. The app specification sections 9.3, 9.4, 9.9 and 10 remain the design. Work stays in the current checkout.

## Implementation and verification

- [x] Add failing JVM regressions for volume input gating, repeats, ring/follow-up priority, hint lifetime, timer shortening and sheet lifetime/navigation.
- [x] Add a pure volume reducer and ViewModel entry point. Forward both key phases through public Activity `onKeyDown`/`onKeyUp` callbacks, gated by Live, settings and overlays. Ignore repeated down events and consume matching releases across route changes. The planned `dispatchKeyEvent` override is restricted by this AndroidX version; no lint suppression is needed with the public callbacks.
- [x] Track the first-use hint in ViewModel state; persist that it was shown only on Live, and expire after six seconds.
- [x] Model timer-sheet identity, last interaction and route in the ViewModel. Derive its displayed end from the session, expire four seconds after opening/last press, close on expiry/completion/navigation/replacement, and link to its recipe.
- [x] Complete clock labels in Then and use the device clock format in the sheet. Keep countdowns unchanged and refresh clock labels after system time/zone changes.
- [x] Run `gradlew.bat assembleDebug testDebugUnitTest lintDebug --offline --console=plain`, review the diff, run `git diff --check`, and record results in README and milestone notes.

The automated checks exercise state transitions with an injected clock. Physical volume interception, system volume, layouts, modal focus, locale/time-zone refresh, screen-off alarms and reboot recovery require a connected device; record these honestly if unavailable. Milestone 6 motion and hold gestures remain outside this change.
