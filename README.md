# Four Burners

A native Android app that runs an imported cooking schedule for multiple dishes, showing the current hands-on step, unattended timers that ring like alarms, and upcoming work, with a card for each recipe and a view of what every tool is doing.

## Overview

Four Burners imports `cookplan` v1 JSON supplied by an AI assistant or another sender. The sender supplies the schedule; the app simulates progress, tracks timer dependencies, and projects the remaining cook as steps run early or late. The source of truth is [the app specification](plans/four-burners-android-spec.md).

## Current progress

| Area | Status |
|---|---|
| **Plan parsing and validation** — extract and validate cookplan JSON within shared text | Implemented with unit tests |
| **Schedule simulation** — projection, tool capacity, slip, interrupts, extensions, undo | Implemented with unit tests, including tool and ingredient state queries |
| **Import** — sample, clipboard paste, text share target, `cookplan://` links, replacement confirmation | Implemented; device checks pending |
| **Live and full schedule** — foreground countdowns and timer catch-up on resume | Implemented; device checks pending |
| **Finish summary** — recorded elapsed time versus scheduled duration | Implemented with unit tests; device checks pending |
| **Session persistence and settings** — atomic JSON save/restore, stale-session prompt, completed summary retained until Close | Implemented with unit tests; device checks pending |
| **Alerts** — exact alarms, ringing until silenced, notifications with Done/Silence/+1 min, reboot rescheduling | Implemented with unit tests for the logic; device checks pending |
| **Recipe cards** — ingredients under each step, servings in steps of 0.5, gram weights, progress during a cook | Implemented with unit tests for the data; screen not yet checked on a device |
| **Kitchen** — each tool's state, who has it and until when, next state changes | Implemented with unit tests for the data; screen not yet checked on a device |
| **Saved meals** — explicitly keep completed combinations, notes, servings and recorded timing; reopen recipes or cook again | Implemented with storage and flow tests; device checks pending |
| **Volume buttons, timer sheet, full Adjust sheet, motion, haptics, branding** | Remaining work |

This is a prototype. Milestones 1 to 4 are implemented, and none has completed its device checks: screen-off ringing, lock-screen actions, reboot recovery and every screen layout still need a phone or emulator. See [verification notes](docs/milestones.md).

## Tech Stack

- **Language:** Kotlin (JVM 17; versions in `gradle/libs.versions.toml`)
- **UI:** Jetpack Compose (Material 3, no navigation library — conditional rendering)
- **State:** ViewModel + StateFlow
- **Serialization:** kotlinx.serialization (JSON)
- **Min SDK:** 26 (Android 8.0)
- **Target SDK:** 37 (compile SDK 37.2)

## Project Structure

```
app/src/main/java/app/fourburners/
├── engine/          SessionEngine, Simulator, Alerts, ToolChanges — core scheduling logic
├── model/           Plan, Session data classes
├── parse/           PlanExtractor, PlanParser, PlanValidator
├── recipe/          RecipeCard, Amounts — card data, scaling, gram weights (pure Kotlin)
├── format/          Times
├── alarm/           AlarmScheduler, receivers, RingingService, Notifications
├── data/            SessionStore, Settings, SessionController
├── ui/              AppViewModel + all Compose screens
│   ├── screens/     Empty, Import, Live, Schedule, Kitchen, Recipe, Done
│   └── theme/       Dark Material3 theme, recipe colors
└── MainActivity.kt  Entry point, share-intent handling, screen routing

plans/               Spec, mockups, brand assets, sample plans
```

## Build & Run

### Prerequisites
- Android Studio compatible with the project's Android Gradle plugin
- JDK 17
- Android SDK with platform 37.2 and Build Tools 37.0.0

### Gradle (command line)
```bash
./gradlew assembleDebug          # build debug APK
./gradlew :app:test              # run unit tests
./gradlew compileDebugKotlin     # verify compilation only
./gradlew lintDebug              # Android lint
```

### In Android Studio
1. Open this project directory
2. Sync Gradle files when prompted
3. Run the `FourBurners` app configuration (connected device or emulator)

## Send a plan

Give the sender [these instructions](plans/sender-instructions.txt), then share its text response to Four Burners or copy it and press **Paste plan**. **Load sample** opens the bundled reference plan. Inspect the import preview and press **Start cooking**; replacing an active cook requires **Replace**, while **Keep** returns to the existing cook.

## Recipe cards and Kitchen

- Tap a recipe chip on the import preview or the full schedule, or the recipe name at the top of Live, to open that recipe's card. Back returns to where it was opened.
- **Serves** steps by half a serving, from 0.5 up to four times the plan's servings. It changes ingredient amounts only; step times and the schedule stay as planned, and the card says so while it is scaled.
- **Grams** shows a weight where the plan supplied one or the unit is already a mass unit. Other amounts stay as written; the app never estimates a weight from a volume.
- During a cook, **Track progress** fades finished steps, marks the running one and shows when pending steps are expected to start. The card is read-only.
- **Kitchen** appears on Live when the plan declares tools.
- Completed cooks keep their recipe links on Done. Recipe cards include the step's detail text where supplied.

## Saved meals

On Done, **Close** asks **Keep this meal?** Choose **Save meal** to keep the recipes, chosen servings and recorded cook times, with an optional name and note; choose **Discard** to clear the cook. Back dismisses the prompt and leaves the completed cook open. Nothing is saved automatically, and ending an unfinished cook uses the existing End session flow.

Open **Saved meals** from the home screen, Done, or Live's Adjust sheet. Each saved meal shows its date, actual versus planned duration, servings, note and recipe cards. **Cook again** opens a fresh plan preview with the original schedule and saved servings. Starting it resets all step states and timestamps; replacing a current cook still requires confirmation. Deleting a saved meal requires confirmation and leaves any current cook untouched.

Saved meals stay on this device independently of the current session. Display changes on an archived recipe card do not edit the saved cook. If saving fails, the completed cook stays open for retry.

## Manual verification still required

- Paste and share the reference plan from another app, with Four Burners both closed and already open.
- Confirm countdowns update, then background and resume the app after a timer ends.
- Finish the sample; verify the Done summary stays stable, survives reopening, and its recipe links work. Close should offer Save meal / Discard; Back should keep the completed cook open.
- Save a named meal with a note and scaled servings, restart the app, reopen its recipes, then Cook again. Verify a fresh preview/session, saved servings, and unchanged recorded history. Check Discard saves nothing and deleting a saved meal leaves a current cook untouched.
- Share a plan during a cook; verify Keep preserves progress and Replace starts the new plan.
- Verify activity recreation and recovery from an interrupted or corrupt session file.
- Screen-off ringing, Silence/Done from the lock screen, and reboot recovery.
- Open each recipe's card from the Import chips, the Live overline and the Full schedule chips; step servings by 0.5, switch to Grams, and check Back returns to where it was opened.
- Open Kitchen during a cook and compare each tool's state and occupant with the schedule.
- Check the recipe card, Kitchen and the three-button Live bottom row at system font scale 1.3 on a narrow phone.
- After the input milestone: drive Live with volume keys without changing device volume.
