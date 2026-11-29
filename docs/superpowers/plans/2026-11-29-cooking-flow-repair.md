# Cooking flow repair

Scope approved by the user after the project review: make import → live timers → completion reliable before adding background alarms.

## Design

Keep the single-activity Compose structure and existing pure engine. The ViewModel owns the current clock and advances the session; Compose starts a lifecycle-aware foreground tick loop. Advance immediately on restore and on resuming. Persist engine changes, retaining a finished session until the user closes its summary. Use a lifecycle-owned ViewModel so recreation preserves an import preview.

Read clipboard text only when Paste is pressed. Register the text/plain share target and consume incoming shares once. Import previews cannot destroy a saved active session; returning from import restores its screen. Use actual scheduled finish offsets for planned duration, step start timestamps for countdowns, and final recorded end times for summaries.

Background alarms, recipe/Kitchen screens, input shortcuts, settings, and animation remain subsequent milestones. No new navigation framework is needed for this repair.

## Implementation and verification

- [x] Build the existing app with cached Gradle and SDK access. The first test compilation then exposed the new regression APIs that were not yet implemented.
- [x] Add regression tests for timer catch-up, passive completion, stable completion summaries, close, invalid import, import cancellation, countdowns, and concurrent planned durations. Use an injected clock and in-memory session repository for ViewModel tests.
- [x] Fix persistence and ViewModel state transitions, then run the focused regressions.
- [x] Connect lifecycle ticks, clipboard and share input, and retained Done state to Compose. Correct countdowns and preview/summary durations, make the schedule scrollable, and support system Back for import/schedule.
- [x] Add the spec's Replace/Keep confirmation after code review identified the active-cook overwrite; reproduce the failure and test the correction.
- [x] Run all unit tests, assembleDebug, and lintDebug. Check the merged manifest for the share filter and absence of INTERNET.
- [x] Update README and record exactly what was verified and what needs device testing in `docs/milestones.md`.

Tests should reproduce behavior rather than mirror layout/source implementation. Device checks: clipboard paste; cold and warm share; countdown across background/resume; finish and reopen summary; import cancellation during a cook.
