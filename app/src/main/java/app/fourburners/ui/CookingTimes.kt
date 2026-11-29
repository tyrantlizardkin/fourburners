package app.fourburners.ui

import app.fourburners.model.Kind
import app.fourburners.model.Plan
import app.fourburners.model.Session

data class CookSummary(val elapsedSec: Int, val plannedSec: Int, val activeSec: Int) {
    val diffSec: Int get() = elapsedSec - plannedSec
    val freeSec: Int get() = (elapsedSec - activeSec).coerceAtLeast(0)
}

object CookingTimes {
    fun plannedSec(plan: Plan): Int = plan.steps.maxOfOrNull { it.plannedStartSec + it.durationSec } ?: 0

    /** Signed: negative means the hands-on step has gone over its estimate. */
    fun remainingSec(session: Session, stepId: String, nowMs: Long): Int {
        val step = session.plan.steps.first { it.id == stepId }
        val state = session.steps.getValue(stepId)
        val endMs = requireNotNull(state.startedAtMs) + (step.durationSec.toLong() + state.extraSec) * 1000L
        return ((endMs - nowMs) / 1000L).toInt()
    }

    /** Summary uses recorded events, so leaving it open never increases the cook time. */
    fun summary(session: Session): CookSummary {
        val endMs = session.steps.values.mapNotNull { it.endedAtMs }.maxOrNull() ?: session.startedAtMs
        val intervals = session.plan.steps.filter { it.kind == Kind.ACTIVE }.mapNotNull { step ->
            val state = session.steps.getValue(step.id)
            val start = state.startedAtMs ?: return@mapNotNull null
            val end = state.endedAtMs ?: return@mapNotNull null
            start to end
        }.sortedBy { it.first }
        // Interrupts can overlap a hands-on step: count the union of their intervals.
        var activeMs = 0L
        var coveredThrough = session.startedAtMs
        intervals.forEach { (start, end) ->
            activeMs += (end - maxOf(start, coveredThrough)).coerceAtLeast(0)
            coveredThrough = maxOf(coveredThrough, end)
        }
        return CookSummary(((endMs - session.startedAtMs) / 1000L).toInt(), plannedSec(session.plan),
            (activeMs / 1000L).toInt())
    }
}
