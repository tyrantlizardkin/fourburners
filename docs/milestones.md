# Verification notes

## 2026-11-29 — Import, live timers, and completion repair

This is a repair pass on the UI skeleton, not completion of Milestones 1 or 2.

Implemented:

- Clipboard paste and a `text/plain` share target. Incoming shares are consumed once; a lifecycle-owned ViewModel preserves previews during activity recreation.
- A lifecycle-aware foreground clock loop advances and persists actual timer events, immediately catching up on restore/resume. Unchanged timer ticks do not rewrite the session file.
- Completed sessions stay in memory and storage until Close, including when the final step is passive. Reopening restores the Done screen.
- Import previews preserve the existing cook. Cancel/Keep resumes it; overwriting an active cook requires Replace.
- Planned durations use the scheduled finish offset rather than the sum of concurrent durations. Countdown estimates use actual step starts and extensions. Summary durations use recorded completion times and the union of hands-on intervals.
- Atomic session writes, basic stored-state consistency checks, scrollable Live/schedule content, and Back handling for Import and Schedule.

Verified on this checkout:

| Check | Result | Method |
|---|---|---|
| Debug APK | Passed | `gradlew.bat assembleDebug testDebugUnitTest lintDebug --offline --console=plain` |
| JVM tests | 106 passed; zero failures/errors | 92 existing engine/parser/purity tests, 10 ViewModel regressions, 4 time-calculation/formatting tests |
| Replacement regression | Reproduced before the fix; passed afterward | Test asserted that starting a preview must not overwrite the stored active cook |
| Android lint | Passed: zero errors, 10 warnings | Same Gradle invocation; remaining warnings concern portrait orientation, missing application icon, and existing composable naming |
| Manifest | Text share filter present; INTERNET absent | Inspected the generated merged debug manifest |
| Code review | Replacement finding fixed; follow-up found no further correctness issues | Independent read-only review of the change |
| Whitespace | Passed | `git diff --check` |
| Physical device/emulator | Not verified | `adb devices` returned no connected devices |

The standard Gradle wrapper works with access to the installed SDK and caches. Lint dependencies were downloaded once before the final offline verification. The local, gitignored SDK property was corrected to escape the Windows drive separator.

Still requiring device verification: clipboard access; cold/warm sharing; lifecycle pause/resume and activity recreation; replacement dialog dismissal; final summary display/reopen/Close; AtomicFile recovery after interrupted/corrupt writes. Unit tests exercise these state transitions with an injected clock and in-memory repository, not Android storage or UI.

Remaining planned work includes engine tool/ingredient queries, alert logic, background alarms and lock-screen actions, settings and stale-session discard prompts, recipe cards/scaling/grams, Kitchen, volume controls, motion/haptics, branding, and the full acceptance review. Foreground catch-up does not ring alarms with the screen off.
