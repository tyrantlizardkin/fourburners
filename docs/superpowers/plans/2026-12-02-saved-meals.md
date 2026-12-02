# Saved meals implementation plan

**Goal:** Ask whether to keep a completed meal when Close is pressed; retain only explicitly saved combinations, with recipes, servings and recorded timing, and allow a fresh cook from them.

**Architecture:** A local atomic JSON archive stores completed session snapshots independently of the active session. The ViewModel owns the close prompt and routes to the saved-meal list, detail, recipe cards and a fresh Import preview. Saving must finish before clearing the current session; failures leave the prompt and cook intact. Ending an unfinished cook keeps the existing flow.

**Tech stack:** Kotlin, kotlinx.serialization, StateFlow, Jetpack Compose, JUnit.

## Approved behavior

- Close on Done asks “Keep this meal?” with optional name/note and Save meal / Discard.
- Back dismisses the prompt without deleting anything. No automatic history.
- Saved meals persist locally, newest first. A saved meal shows recorded and planned duration, notes, chosen servings and recipe links.
- Cook again opens Import with the original plan and saved servings; Start creates new timestamps and step states. Import cancellation preserves any existing cook.
- Saved recipe cards are reference views; changing displayed servings there does not edit the archived cook or current cook. Done also exposes recipe links.
- Saving errors are visible and leave the completed cook available. Corrupt archive files are preserved and cannot be overwritten by a new save.
- Saved meals may be deleted after confirmation; deleting an archive never affects the active cook.

## Tasks

- [x] Add archive roundtrip, atomic recovery, corrupt-file preservation and failure tests in `app/src/test/java/app/fourburners/data/SavedMealsTest.kt`; run `gradlew.bat testDebugUnitTest --offline --console=plain` and confirm the missing API fails compilation.
- [x] Add `model/SavedMeal.kt` and `data/SavedMeals.kt`, using `AtomicJsonFile` and a repository interface for failure injection. Save completed snapshots with stable IDs across retries.
- [x] Add `ui/SavedMealsFlowTest.kt` for prompt dismissal/discard, save/reload, failed saves, unfinished cooks, archive navigation across ticks, and fresh replay with preserved servings.
- [x] Extend `ui/AppViewModel.kt` for close decisions, archive routes and recipe reference context; wire the archive in `App.kt`.
- [x] Add `ui/screens/SaveMealDialog.kt` and `SavedMealsScreen.kt`; wire `MainActivity.kt`, `EmptyScreen.kt`, `DoneScreen.kt`. Render step details on recipe cards.
- [x] Run `gradlew.bat assembleDebug testDebugUnitTest lintDebug --offline --console=plain`, inspect test reports and `git diff --check`, review the finished flow, and update README/verification notes. Device checks must be reported separately if no device is available.

Changes stay in the current checkout for review; no commit or publishing is required.
