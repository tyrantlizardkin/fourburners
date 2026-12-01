package app.fourburners.engine

import app.fourburners.model.Kind
import app.fourburners.model.Session
import app.fourburners.model.Status

/** A null step identifies a hands-free interval rather than a cooking instruction. */
data class ThenItem(val stepId: String?, val startMs: Long, val endMs: Long, val freeSec: Int = 0)

object Then {
    fun items(session: Session, nowMs: Long): List<ThenItem> {
        val current = SessionEngine.advance(session, nowMs)
        val steps = current.plan.steps.associateBy { it.id }
        val projected = SessionEngine.project(current, nowMs)
        var occupiedUntil = projected.filter {
            steps.getValue(it.stepId).kind == Kind.ACTIVE && current.steps.getValue(it.stepId).status == Status.RUNNING
        }.maxOfOrNull { it.endMs } ?: nowMs
        val result = mutableListOf<ThenItem>()
        projected.filter {
            steps.getValue(it.stepId).kind == Kind.ACTIVE && current.steps.getValue(it.stepId).status == Status.PENDING
        }.sortedBy { it.startMs }.forEach { step ->
            val gapSec = ((step.startMs - occupiedUntil) / 1000L).coerceAtLeast(0L)
            if (gapSec >= 120L) result += ThenItem(null, occupiedUntil, step.startMs,
                gapSec.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            result += ThenItem(step.stepId, step.startMs, step.endMs)
            occupiedUntil = maxOf(occupiedUntil, step.endMs)
        }
        return result
    }
}
