# Four Burners

A native Android app that runs an imported cooking schedule for multiple dishes, showing the current hands-on step, unattended timers, and upcoming work.

## Overview

Four Burners imports `cookplan` v1 JSON supplied by an AI assistant or another sender. The sender supplies the schedule; the app simulates progress, tracks timer dependencies, and projects the remaining cook as steps run early or late. The source of truth is [the app specification](plans/four-burners-android-spec.md).

## Current progress

| Area | Status |
|---|---|
| **Plan parsing and validation** — extract and validate cookplan JSON within shared text | Implemented with unit tests |
| **Schedule simulation** — projection, tool capacity, slip, interrupts, extensions, undo | Implemented with unit tests; tool/ingredient queries remain |
| **Import** — sample, clipboard paste, text share target, replacement confirmation | Implemented; device checks pending |
| **Live and full schedule** — foreground countdowns and timer catch-up on resume | Implemented; device checks pending |
| **Finish summary** — recorded elapsed time versus scheduled duration | Implemented with unit tests; device checks pending |
| **Session persistence** — atomic JSON save/restore, completed summary retained until Close | Implemented; file recovery checks pending |
| **Background alarms and lock-screen actions** | Not implemented |
| **Recipe cards, scaling, grams, Kitchen** | Not implemented |
| **Volume buttons, Adjust/settings, motion, haptics, branding** | Remaining work |

This is a prototype. Milestones 1 and 2 have not completed their full acceptance checks. Screen-off ringing and reboot alarm recovery are still future work; foreground timer catch-up does not provide background alerts. See [verification notes](docs/milestones.md).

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
├── engine/          SessionEngine, Simulator — core scheduling logic
├── model/           Plan, Session data classes
├── parse/           PlanExtractor, PlanParser, PlanValidator
├── data/            SessionStore (JSON persistence)
├── ui/              AppViewModel + all Compose screens
│   ├── screens/     EmptyScreen, ImportScreen, LiveScreen, ScheduleScreen, DoneScreen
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

## Manual verification still required

- Paste and share the reference plan from another app, with Four Burners both closed and already open.
- Confirm countdowns update, then background and resume the app after a timer ends.
- Finish the sample; verify the Done summary stays stable, survives reopening, and Close clears it.
- Share a plan during a cook; verify Keep preserves progress and Replace starts the new plan.
- Verify activity recreation and recovery from an interrupted or corrupt session file.
- After the alarm milestone: screen-off ringing, Silence/Done from the lock screen, and reboot recovery.
- After the input milestone: drive Live with volume keys without changing device volume.
