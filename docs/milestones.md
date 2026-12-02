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

## 2026-12-02 — Milestone 4: reference screens

Recipe card with scaling, grams and progress tracking; Kitchen screen. Tasks 22–24 of the implementation plan. Nothing here was committed: this session was asked not to touch git.

Implemented:

- `recipe/RecipeCard.kt`: one recipe's steps in topological order (ties by planned start), each with the ingredients it uses, plus hands-on and total time and the "Also needed" list.
- `recipe/Amounts.kt`: fraction formatting, per-unit display rounding when scaled, the servings stepper limits, gram weights from supplied `grams` or a mass unit only, gram rounding, and the row and "Amounts scaled" wording.
- `engine/ToolChanges.kt`: the next tool state changes from the projection, skipping steps that leave a tool as it already is.
- Recipe screen (§9.7, §9.8): header, servings stepper with Reset, As written / Grams, collapsible "All ingredients (n)", numbered step rail, "Also needed", notes, grams footnote. During a cook, behind "Track progress": done steps fade with a check, the running step is a tinted "now" card with its remaining time, running timers count down, pending steps show their projected start.
- Kitchen screen (§9.6): one row per tool with its state, who has it and until when, pool counts, and "Coming up".
- Entry points: Import chips, the Live overline's recipe name, Full schedule chips. Live shows "Kitchen" only when the plan has tools. Back returns to where the card was opened.
- Servings are stored per recipe in settings during a cook. Servings chosen on a card opened from the Import preview are held with the preview and become the cook's at Start; Keep or a new shared plan drops them.

Verified on this checkout:

| Check | Result | Method |
|---|---|---|
| Debug APK, JVM tests, lint | Passed | `gradlew.bat assembleDebug testDebugUnitTest lintDebug --offline --console=plain`, output in `build/m4-green.txt` |
| JVM tests | 179 passed; zero failures/errors (141 before this milestone) | Counted from `app/build/test-results/testDebugUnitTest` |
| §13 "Recipe card, scaling, grams" list | Passed | `RecipeCardTest`, `AmountsTest`; ingredient states were already covered by `EngineQueriesTest` |
| Kitchen wording and "Coming up" | Passed | `ToolChangesTest`, `KitchenTextTest` |
| Card and Kitchen routing, servings storage | Passed | `RecipeRoutingTest` with an injected clock, in-memory session store and a temp settings directory |
| New tests fail without the feature | Confirmed | First run failed to compile on the missing `ToolChanges`, `Amounts`, `recipeCard` (`build/m4-red.txt`) |
| Pure packages | Passed | `PurityTest` covers `recipe` |
| Android lint | Zero errors | Same Gradle invocation |
| Manifest | INTERNET absent | Searched the merged debug manifest |
| Recipe and Kitchen screens on a device or emulator | Not verified | No emulator system image is installed and `adb devices` listed nothing |
| Acceptance 9 and 10 on screen | Not verified | Same reason; the data behind both is unit-tested, the layouts are not |

Still requiring a device: every layout on the two new screens (step rail, "now" card, stepper, segmented control, chips wrapping), font scale 1.3, the three-button Live bottom row on a narrow phone, and Back from each entry point.

Left for later milestones as planned: hold-to-repeat on the stepper and hold-to-peek (6), the timer sheet's link to the card and the remaining Adjust switches (5), all motion (6).

Milestone 3 has no note in this file. Its code and tests are present and green, but its device checks (screen-off ringing, lock-screen actions, reboot) are not recorded anywhere as performed.

## 2026-12-02 — Opt-in saved meals after Milestone 4 review

User-approved addition: Close on Done asks “Keep this meal?” Save meal retains the completed combination, chosen servings, recorded session timing, optional name and note. Discard clears only the current cook. Back dismisses the prompt without saving or clearing; unfinished cooks retain the existing End session flow.

Implemented a separate atomic local archive, a newest-first Saved meals list and detail view, archived recipe cards and Cook again through the existing Import preview/replacement flow. Replay creates a fresh session using the original schedule and saved servings. Displayed serving adjustments on archived cards do not edit history or current settings. Deleting a saved entry requires confirmation. Failed saves retain the completed cook; corrupt archives are preserved and protected from overwriting. Done now exposes recipe links, and recipe cards render step detail text.

Verified:

| Check | Result | Method |
|---|---|---|
| Baseline unit tests | Passed before implementation | `gradlew.bat testDebugUnitTest --offline --console=plain` |
| Debug APK, JVM tests, lint | Passed | `gradlew.bat assembleDebug testDebugUnitTest lintDebug --offline --console=plain`; output in `build/saved-meals-verify.txt` |
| JVM tests | 193 passed; zero failures/errors (179 before this addition) | XML reports in `app/build/test-results/testDebugUnitTest` |
| New archive and flow tests | 14 passed | `SavedMealsTest`, `SavedMealsFlowTest`: archive roundtrip/recovery/corruption, unfinished-session rejection, prompt dismissal/discard, save failure, servings/timing retention, saved-card routing, fresh replay, current-cook preservation and deletion isolation |
| Missing-feature failure | Confirmed before implementation | Tests failed to compile on missing saved-meal APIs; output in `build/saved-meals-red.txt` |
| Android lint | Zero errors, 15 warnings | Generated lint report |
| Independent read-only review | No actionable correctness findings | Reviewed save-before-clear, retry deduplication, reference isolation, replay and navigation |
| Whitespace | Passed | `git diff --check` |
| Device/emulator | Not verified | `adb devices` listed no devices |

Device checks remaining: prompt Back/outside dismissal, keyboard and large-font sizing, activity recreation while entering a name/note, navigation from Empty/Adjust/Done through saved detail and recipe cards, save/discard/delete actions, and replay replacement confirmation. JVM tests verify state and local storage, not Compose interactions. Changes are left uncommitted in the current checkout.
