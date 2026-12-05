# Verification notes

## 2026-12-04 ? Milestone 6: motion, haptics and hold controls

Implemented the approved remaining tasks 28?30 and 32?33; existing branding is retained. Central motion tokens cover presses, step/timer transitions, shared elements, rolling values, progress, amounts, clock labels, screen transitions and completion tiles. App/system reduced motion cancels transforms and uses fades; ringing retains its pulse. Added a debug-only production-component gallery, system-respecting action haptics, repeating controls, bounded servings rejection, 1.2-second hold-to-end with an accessible confirmation route, and same-window recipe peek. Holds cancel when their route or lifecycle stops being active. Live paints the status inset with the current recipe color. Duration/count plurals and the approved shape set are used in the finish pass.

Device testing found a real crash when an outgoing cook snapshot had pending step timestamps but its newer clock selected a running step. `LiveRenderState` now advances one coherent session before deriving visible IDs/rings; atomic gallery frames use the same invariant. Regression tests cover the expired timer/follow-up case. Review also corrected scroll retention, completed-step semantics, interrupted-fade alpha, navigation cancellation and the exact End-release deadline.

Verification:

- **Clean app build, full JVM suite and lint passed:** `gradlew.bat :app:clean assembleDebug test lintDebug --offline --console=plain '-Pkotlin.incremental=false' '-Pkotlin.compiler.execution.strategy=in-process'`, `build/m6-final-verify.txt`. **230 tests, zero failures/errors; lint zero errors, 25 warnings.** App build outputs were cleaned; the working checkout contains the uncommitted implementation.
- Release Kotlin compilation passed in the integration checks; final repeat recorded in `build/m6-release-final.txt`.
- Independent motion specification, motion quality and gesture reviews approved after fixes. `git diff --check` is part of the handoff check.
- **Pixel 6a:** installed the updated debug APK; opened the gallery, scrolled through its final Done-tiles example, opened/cancelled the reference preview, and returned home. `build/m6-phone-motion-final.txt`, `build/m6-phone/motion-results.json` and captured screens/XML. The saved archive was byte-for-byte unchanged, and no cooking session was started. The phone disconnected before the additional physical gesture pass, so that pass is not claimed.
- **Emulator:** initial integration smoke passed repeating +1 min and release cancellation, volume Done, Undo, safe End tap, early-release cancellation and completed hold. Live/Kitchen/Adjust at font scale 1.3 and system reduced motion were captured and visually inspected (`build/m6-device-gestures.txt`, `build/m6-device/`). Final targeted repeat after the first-use banner expired added multiple minutes and stopped on release. A later expanded smoke run was not completed: stale UI dumps and the transient first-use layout made its fixed-coordinate hold unreliable. The script now requires fresh dumps and lets the banner expire. No expanded-run success is inferred.

Section 14 acceptance audit:

| Criterion | Evidence and limits |
|---|---|
| 1. Build and tests | Clean app build and all available JVM tests passed; source checkout remains uncommitted. Release compile separately checked. |
| 2. Shared reference preview | Emulator ACTION_SEND and Pixel sample preview show 3 recipes, 53 min, 18 steps. |
| 3. Reference completion | Existing reference simulation/ViewModel tests reach Done on schedule; a full physical reference cook was not run. |
| 4. No INTERNET | All three generated merged manifests scanned; permission absent. |
| 5. Pure engine/parser/model | `PurityTest` passed. |
| 6. Invalid tool schedules | Existing parser/validator regressions passed, including named tool/state/capacity failures. |
| 7. Screen-off ringing | Alarm logic tests pass; physical screen-off/audible/lock-screen acceptance remains unverified in this milestone. |
| 8. Volume-only cook | Full reference ViewModel regression passes; emulator Done/Undo smoke passes. Full physical cook remains pending. |
| 9. Recipe/scaling/grams | Recipe/amount tests pass; repeat/rejection implementation reviewed. Broad final physical recipe interaction and all large-font layouts remain pending. |
| 10. Kitchen | Queries/wording tests pass; emulator large-font screen inspected. |
| 11. Hold-to-end | Timing and exact-release regressions pass; emulator tap/early release/long hold passed on the integration build. Physical hold not completed before disconnection. |
| 12. Reduced motion | OR-policy, token-source checks and reset behavior reviewed; emulator system-zero smoke captured. Full physical preference-toggle walkthrough remains pending. |

Remaining manual work: TalkBack/custom-action walkthrough, predictive Back gesture completion/cancellation on a gesture-navigation device, all-screen font-scale audit, measured frame/recomposition inspection, full reference cook, screen-off/lock-screen alarms and reboot recovery. No subjective haptic-feel or audible-alarm claim is made. Saved meals were preserved; local phone backups are ignored artifacts in `build/m6-phone-before/`. Changes are left uncommitted.

## 2026-12-03 — Save uncooked imports; pie plan conversion and transfer

User requested converting their Maple Pecan Pie and Pumpkin Pie recipes and placing the plan in the existing Saved meals collection. Added **Save meal** to a valid Import preview. Uncooked entries use a backward-compatible `isPlan` flag and strictly pending step states with no cook timestamps; completed saved meals keep existing validation and history. Uncooked list/detail screens show **Not cooked yet**, planned time and **Cook this meal**. Saving leaves any active cook and settings intact; failures retain the preview. Replay and confirmed deletion use the existing guarded flows.

Created `plans/maple-pecan-and-pumpkin-pies.cookplan.json`: two separate homemade crusts, 48 steps, one oven, 387 minutes including cooling. Retained supplied ingredients, optional variations and doneness cues; approximate gram weights are identified. Pecan bakes first at 350°F, followed by pumpkin's 400°F par-bake, 425°F hot bake and 350°F finishing stage. Oven transitions, handling actions, resting and cooling are explicit. Baking timers lead to human doneness checks; they do not automatically certify food as done. Cooling was explicitly adapted and communicated: counter cooling followed by refrigeration, preserving approximately 3 hours 45 minutes total for pecan and at least 2 hours for pumpkin. The recipe notes link FDA egg-safety guidance and shorten the counter period in hot rooms.

Verification:

- Debug APK, full JVM suite and lint passed: `gradlew.bat assembleDebug testDebugUnitTest lintDebug --offline --console=plain`, `build/pies-saved-meal-verify.txt`. **215 tests, zero failures/errors; lint zero errors, 19 warnings.**
- Seven new storage/flow tests cover uncooked roundtrip, legacy archive compatibility, rejection of recorded cook fields, preview servings, active-cook/settings preservation, failed-save preservation, replay replacement and deletion isolation. Focused Saved* suite: 21 passed after reproducing missing behavior.
- `ImportedPiePlanTest` runs the actual parser/validator and engine: all 48 projected start/end times match the plan, no resource/state/single-cook conflicts, and simulation reaches Done at 387 minutes. Ingredient/doneness assertions preserve both crusts and supplied bake targets.
- Independent read-only review found no actionable issues in the new archive/save flow or schedule.
- Installed updated debug APK on Pixel 6a, imported the compressed cookplan link, and tapped **Save meal** in the preview. Verified the saved entry's complete plan, pending states, no cook timestamps and no new session/timers. Reopened the app, entered Saved meals and opened the same entry: **Not cooked yet**, both recipe links, **Planned 387 min**, **Cook this meal**. `build/device-m5/pie-transfer-result.json`, `saved-pies-restored.png` and UI XML record the result. The collection initially contained zero saved entries; preservation logic and tests also cover existing entries.
- Left the requested meal open on the phone. No cooking started. Source and data changes remain uncommitted; `git diff --check` passed.

## 2026-12-03 — Existing brand artwork integration (M6 task 31)

User requested completing branding ahead of the remaining M6 work. Integrated the supplied SVG artwork, preserving its path geometry and colors: transparent lockup on Empty at 190 dp with the drawn lettering and accessible app name; adaptive color launcher icon on Background; monochrome themed-icon layer; centered splash mark on Background. The Activity switches from its launch theme to the dark app theme before creating content. No new runtime dependencies.

Converted the four supplied SVGs with Android tooling's `Svg2Vector` (`sdk-common` 32.5.3); no conversion diagnostics. The adaptive foreground wraps the original art in a 48 dp square within a 108 dp viewport so the stove fits the 66 dp safe circle. The monochrome alpha mask composites the source's light polygon shapes and subtracts its dark cutouts with Java `Area`; it omits the paper background. Source artwork is unchanged. The throwaway conversion/rendering helpers and logs are in ignored `build/`.

| Check | Result | Method |
|---|---|---|
| Vector conversion and rendering | Passed | `build/brand-conversion.txt`, `build/brand-render.txt`; Android `Svg2Vector` and `VdPreview` |
| Match to supplied previews | Passed | Visually compared lockup and mark; rendered lockup composited over Background versus the provided 2× PNG has mean channel error below 0.07/255 and only 0.062% of pixels differing by over 16 levels. Mark: below 0.057/255 and 0.034%. Differences are at anti-aliased edges. `build/brand-preview/comparison.json` |
| Debug APK, unit tests and lint | Passed | `gradlew.bat assembleDebug testDebugUnitTest lintDebug --offline --console=plain`; `build/brand-verify.txt`; 206 tests, zero failures/errors; lint zero errors, 19 warnings |
| Pixel 6a installation and home | Passed | Installed with `adb install -r`; confirmed the 190 dp lockup image, accessible name and removal of placeholder title text. `build/device-m5/brand-home.png` and XML |
| Pixel 6a cold-launch splash | Passed | Captured during a force-stop/cold launch: supplied detailed mark centered on Background. `build/device-m5/brand-launch-1.png` |
| Adaptive color icon | Passed on device | Inspected Android App info's actual icon rendering: all four burners and stove visible within the circular mask. `build/device-m5/brand-app-info.png` |
| Monochrome icon | Rendered and inspected locally | Android `VdPreview` rendered the alpha mask correctly; launcher theming toggle was not changed on the user's phone |
| Independent read-only review | No actionable findings | Reviewed resources, safe-zone scaling, monochrome derivation, manifest and theme reset |
| Whitespace | Passed | `git diff --check` |

Lint warnings include two large intrinsic vector sizes, the detailed monochrome path length, and a missing-monochrome warning on the v26 icon variant (the API 33 variant supplies the monochrome layer). The missing application icon warning is resolved. API 26–30 launch appearance and themed launcher rendering remain unverified on devices; motion, haptics and hold gestures remain outside this task. Installed the verified build on the connected phone and returned to the app. Changes remain uncommitted alongside M5.

## 2026-12-03 — Milestone 5: kitchen input and clock times

Completed tasks 25–27 against the current checkout, including the partial implementation in `4e3f512`.

Implemented:

- Public Activity `onKeyDown`/`onKeyUp` callbacks forward volume keys to a pure capture/reducer layer and the ViewModel. Both phases are consumed on Live with the setting enabled; repeats do not perform extra actions. Other routes and overlays use normal volume behavior. A fresh down event recovers if a dialog received the previous release.
- Volume down silences timer rings and hold warnings before completing the running follow-up; this priority survives process restore and notification Silence through persisted acknowledgments. Volume up extends the current step or starts the next early in Free. The existing Undo bar applies to volume Done as well.
- The hint is first consumed when Live opens with controls enabled, lasts six seconds, and is not consumed by Empty or Import.
- Timer sheet uses session end times rather than an optimistic local value, so the engine's clamped/refused shortening stays accurate. Four-second dismissal resets after each press. It closes on timer completion, route changes or replacement, and links to the recipe card. Timer sheet implementation is separated from Live.
- Adjust has all three persisted switches and End session confirmation. Clock labels include Then and the timer sheet, respect the device's 12/24-hour setting, and refresh after system clock/time-zone changes. Countdowns stay `mm:ss`. Live button rows use 10 dp separation.

Verified on this checkout:

| Check | Result | Method |
|---|---|---|
| Debug APK, unit tests, Android lint | Passed | `gradlew.bat assembleDebug testDebugUnitTest lintDebug --offline --console=plain`; output in `build/m5-verify.txt` |
| JVM tests | 206 passed; zero failures/errors (193 before M5) | XML reports in `app/build/test-results/testDebugUnitTest` |
| M5 regressions | 13 passed | `KitchenInputTest`: key phases/repeats/lost release, setting/route/sheet gating, Silence/follow-up, hold warning, process restore, Free/extension, hint lifetime, shortening/timeouts, recipe navigation, timer completion and replacement |
| Full reference cook using volume actions | Passed in JVM | Injected clock and real engine/ViewModel; all cooking actions use volume down and reach Done. This does not verify Android hardware dispatch. |
| Tests detect missing/broken behavior | Confirmed | Missing APIs: `build/m5-red.txt`; restore-priority failure: `build/m5-edge-tests.txt`; lost-release failure: `build/m5-review-red.txt` |
| Independent read-only review | Finding fixed; follow-up found no further actionable issues | Reviewer identified dialog-lost key release; added reproducer and fresh-down recovery |
| Whitespace | Passed | `git diff --check` |
| Device acceptance | Partially verified on Pixel 6a, Android 16 | ADB installation, key injection, UI hierarchy inspection, screenshots and app-local session reads; details below |

### Pixel 6a device pass, 2026-12-03

Installed the debug APK with `adb install -r` on a Pixel 6a running Android 16 (1080 × 2400). The package was initially absent. The device artifacts are local and ignored under `build/device-m5/`; the helpers inject real Android key/touch events and inspect the resulting UI and saved session, rather than calling ViewModel methods directly.

| Check | Result | Evidence |
|---|---|---|
| Live volume input | Passed | On the reference sample, volume-up added 60 seconds, `input keyevent --longpress 24` added only another 60 seconds, and volume-down completed `c_on`; `dumpsys audio` stream indices stayed unchanged. `volume-live.json` |
| Deep-link import and replacement | Passed | Imported the explicitly named five-step device fixture through `cookplan://import`, confirmed Replace and verified the new plan. `fixture-import.json` |
| Undo and Free | Passed | Volume Done offered Undo and restored the active step; repeating Done reached Free, then volume-up started the next scheduled step early. `fixture-undo-free.json` |
| Timer adjustment and timeout | Passed | Repeated −1 min clamped at approximately 30 seconds; +1/+5 changed the stored extension by exactly 60/300 seconds. Pressing again kept the sheet open beyond its original timeout; it closed after four seconds without interaction. `fixture-timer-controls.json`, screenshots |
| Timer recipe navigation | Passed | Opened the linked recipe and returned to Live with Back. `fixture-timer-recipe-routing.json` |
| Disabled controls and Adjust | Passed | Normal system volume changes occurred while Adjust was open and while the setting was off on Live, without changing cooking steps. Controls were re-enabled afterward. `fixture-volume-gating.json` |
| Ringing timer → Silence → follow-up Done | Passed | The fixture timer expired during a modal test; the sheet closed, then consecutive volume-down events recorded its acknowledgment and completed its interrupt follow-up while the main active step stayed running. `device-silence-followup.json` |
| Finish using volume input | Passed for the short fixture | Completed the remaining main step, started the final step early and finished with volume keys; all five steps were DONE and the summary displayed. `device-fixture-completed.json`, `fixture-done.png` |
| Clock display and large fonts | Passed for representative fixture screens | Visually inspected Live, Kitchen, Full schedule, Recipe, Adjust and Timer sheet at font scale 1.3, including the three-button Live row. Device 12-hour labels appeared on Live/Then, recipe, schedule, Kitchen and timer sheet; countdowns stayed `mm:ss`. `large-font-clock.json`, `large-*.png` |
| Time-zone broadcast refresh | Passed on Done | Switched America/Phoenix → Etc/UTC: the recorded start label changed from 20:09 to 03:09 without changing session start or step timestamps, then restored America/Phoenix. `timezone-refresh.json`, `done-utc.xml` |
| Cleanup | Passed | Discarded the test cook through Close/Discard; home shows no cook in progress. Restored system font scale 1.0, 24-hour format, America/Phoenix, and original media speaker volume index 12. No meal was saved. `device-cleanup.json`, `audio-restored.json` |

Remaining device acceptance: the complete unmodified 53-minute reference cook driven by physical buttons; timed first-use hint/recreation; a deliberately lost key release while a modal owns focus; volume fall-through inside a timer sheet before it expires; clock-mode toggles at every entry point and timezone refresh on each running screen; richer three-recipe layouts and narrower devices. The timer-sheet volume check crossed the timer's end and therefore demonstrated its automatic return to Live and ring handling instead of proving volume fall-through while the sheet remained open. Some early automation attempts also crossed the four-second sheet timeout; these are not counted as app failures or successful checks. Earlier milestones' screen-off ringing, lock-screen actions and reboot checks remain outstanding. Milestone 6 motion, haptics, hold gestures and branding remain future work. Changes are left uncommitted for review.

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
