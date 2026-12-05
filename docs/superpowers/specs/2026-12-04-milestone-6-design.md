# Milestone 6: motion, haptics, hold gestures and finish

## Scope and source of truth

Complete tasks 28–30 and 32–33 of `docs/superpowers/plans/2026-11-26-four-burners-android.md`, using sections 11.1–11.4 and 14 of `plans/four-burners-android-spec.md`. Task 31 branding is already implemented and verified as recorded in `docs/milestones.md`.

The recommended approach is the full remaining milestone, implemented in small verifiable stages. A gestures-first release would deliver kitchen controls sooner but leave the milestone incomplete. A motion-only release would postpone its accessibility and interaction requirements. Neither alternative changes the existing specification.

## Motion architecture

Centralize press, arrive, settle and fade specifications in `ui/theme/Motion.kt`. Provide reduced motion from either the app setting or system animator scale zero. Replace spring, slide, scale, roll and flip effects with 120 ms fades in reduced mode; stop Free-state ambient motion, retain countdown updates and the ringing border pulse.

Use shared-transition scopes for the Then-to-current title, ended timer-to-interrupt and recipe-name-to-header transitions. Preserve existing navigation, saved-meal flows and session state. Support predictive Back without changing what Back returns to. Keep clock reads and animation state in the smallest practical Compose scope.

Implement every animation listed in section 11.1: press feedback, step completion, timer arrival and ending, ringing, digit changes, extensions, overtime, Free drift, recipe progress, servings and amounts, clock labels, screen transitions and Done tiles. Use the existing exact distances, timings and spring values. No additional ambient effects.

## Haptics and holds

Use one haptic adapter for the seven specified user events, through Android or Compose feedback APIs that respect system settings. Dispatch from successful user actions, including volume-key Done, rather than state changes or recomposition. Keep ringing vibration under its existing service.

Share cancellable hold handling across Live +1 min and servings controls: recognition after 400 ms, repeat every 300 ms, accelerating to 120 ms after five repeats. Cancel on release, cancellation, target removal and navigation. Read current callbacks and limits during repeats; reject feedback must not change servings beyond their existing bounds.

Replace touch End-session confirmation with the 1.2-second Rose hold fill. Early release cancels and drains the fill. A short tap shows the two-second hint. Preserve a normal accessible action with a confirmation dialog. Recipe-name hold opens a half-height peek only while held; ordinary tap retains the full recipe route. Expose named accessibility actions and non-hold alternatives for all hold targets.

## Gallery and finish

Add a debug-only gallery reached through holding the Empty logo, with an accessible alternative and replay demonstrations for each specified effect. Demonstrations exercise production motion components and honor reduced motion. Exclude the route and entry point from release builds.

Audit the complete theme, insets and Live status-bar color, approved corner radii, tabular figures, plurals and copy. Verify layouts at font scale 1.3. Preserve the existing brand artwork.

## Verification and completion

Add focused behavior tests for repeat timing, cancellation, hold completion, limits, haptic event selection and reduced-motion policy where they can meaningfully run on the JVM. Add the planned source check against animation specifications outside Motion.kt. Run debug assembly, the full JVM suite, lint and whitespace checks.

Use a connected device when available for gesture cancellation, TalkBack alternatives, predictive Back, animation/recomposition inspection, font scale and system/app reduced-motion settings. Record all twelve section 14 acceptance criteria separately, with evidence and any checks that remain unverified. Earlier screen-off, lock-screen and reboot checks remain part of final acceptance; unit tests cannot stand in for them. Update README and milestone notes with actual results before claiming completion.

No engine scheduling changes, networking, new artwork or unrelated features are included.
