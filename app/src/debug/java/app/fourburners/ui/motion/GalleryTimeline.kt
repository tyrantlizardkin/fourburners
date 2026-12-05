package app.fourburners.ui.motion

import app.fourburners.engine.SessionEngine
import app.fourburners.model.*
import app.fourburners.ui.Screen

enum class GalleryEffect(val label: String) {
    PRESS("Press"), DONE("Done and Then title"), TIMER_START("Timer starts"), TIMER_END("Timer ends and travels"),
    RING("Ringing border"), DIGITS("Countdown digits"), EXTEND("+1 min"), OVERTIME("Over time"),
    FREE("Free state"), RECIPE("Recipe progress"), SERVINGS("Servings and amounts"), CLOCK("Clock-time toggle"),
    SCREEN("Screen transition"), DONE_TILES("Done tiles")
}

/** A single atomic snapshot: the demo clock never advances ahead of its recorded engine state. */
data class GalleryFrame(val session: Session, val nowMs: Long, val servings: Double = 4.0,
    val clockMode: Boolean = false, val route: Screen = Screen.Live)

object GalleryTimeline {
    val plan = Plan(1, title = "Motion gallery cook", recipes = listOf(
        Recipe("veg", "Roast vegetables", "Vegetables", 4.0,
            listOf(Ingredient("carrots", "Carrots", 200.0, "g"), Ingredient("oil", "Olive oil", 1.0, "tbsp"))),
        Recipe("rice", "Rice", "Rice", 4.0)), steps = listOf(
        Step("prep", "veg", Kind.ACTIVE, "Prepare vegetables", durationSec = 10, plannedStartSec = 0, uses = listOf("carrots", "oil")),
        Step("oven", "veg", Kind.PASSIVE, "Roast vegetables", durationSec = 20, plannedStartSec = 10,
            after = listOf("prep"), timerLabel = "oven", maxHoldSec = 120),
        Step("chop", "rice", Kind.ACTIVE, "Prepare rice", durationSec = 10, plannedStartSec = 10, after = listOf("prep")),
        Step("finish", "veg", Kind.ACTIVE, "Take vegetables out", durationSec = 5, plannedStartSec = 30,
            after = listOf("oven"), interrupt = true),
        Step("serve", "rice", Kind.ACTIVE, "Serve the meal", durationSec = 5, plannedStartSec = 35, after = listOf("finish", "chop"))))

    private fun started() = SessionEngine.start(plan, 1_000_000L)
    private fun prepped() = SessionEngine.done(started(), "prep", 1_010_000L)
    private fun free() = SessionEngine.done(prepped(), "chop", 1_020_000L)
    private fun snapshot(session: Session, now: Long) = GalleryFrame(SessionEngine.advance(session, now), now)

    fun initial(effect: GalleryEffect): GalleryFrame = when (effect) {
        GalleryEffect.DONE, GalleryEffect.TIMER_START, GalleryEffect.RECIPE -> snapshot(started(), 1_000_000L)
        GalleryEffect.TIMER_END, GalleryEffect.RING -> snapshot(free(), 1_029_000L)
        GalleryEffect.FREE -> snapshot(free(), 1_020_000L)
        GalleryEffect.OVERTIME -> snapshot(prepped(), 1_019_000L)
        GalleryEffect.DONE_TILES -> {
            val finish = SessionEngine.done(SessionEngine.advance(free(), 1_030_000L), "finish", 1_035_000L)
            snapshot(SessionEngine.done(finish, "serve", 1_040_000L), 1_040_000L)
        }
        else -> snapshot(prepped(), 1_011_000L)
    }

    fun replay(effect: GalleryEffect, frame: GalleryFrame): GalleryFrame = when (effect) {
        GalleryEffect.DONE, GalleryEffect.TIMER_START, GalleryEffect.RECIPE -> snapshot(prepped(), 1_010_000L)
        GalleryEffect.TIMER_END, GalleryEffect.RING -> snapshot(frame.session, 1_030_000L)
        GalleryEffect.DIGITS -> snapshot(frame.session, frame.nowMs + 1000L)
        GalleryEffect.EXTEND -> frame.copy(session = SessionEngine.extend(frame.session, "chop", 60, frame.nowMs))
        GalleryEffect.OVERTIME -> snapshot(frame.session, 1_021_000L)
        GalleryEffect.SERVINGS -> frame.copy(servings = 4.5)
        GalleryEffect.CLOCK -> frame.copy(clockMode = true)
        GalleryEffect.SCREEN -> frame.copy(route = Screen.Kitchen)
        else -> frame
    }
}
