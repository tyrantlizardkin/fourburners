package app.fourburners.engine

import app.fourburners.model.Kind
import app.fourburners.model.Plan
import app.fourburners.model.Session
import app.fourburners.model.Status
import app.fourburners.model.Step

data class Ring(val stepId: String, val endedAtMs: Long, val followUpId: String?,
                val followUpIsInterrupt: Boolean, val holdPassed: Boolean)
enum class AlarmKind { TIMER_END, HOLD_WARNING, RING_RESUME }
data class AlarmAt(val stepId: String, val atMs: Long, val kind: AlarmKind)

/** The sole definition of timer notification, ringing, and rescheduling behavior. */
object Alerts {
    fun followUp(plan: Plan, passiveId: String): Step? =
        plan.steps.firstOrNull { it.kind == Kind.ACTIVE && passiveId in it.after }

    fun rings(step: Step, plan: Plan): Boolean =
        !(followUp(plan, step.id) == null && (step.maxHoldSec ?: 0) >= 300)

    fun ringing(session: Session, nowMs: Long): List<Ring> {
        val current = SessionEngine.advance(session, nowMs)
        return current.plan.steps.mapNotNull { step ->
            val state = current.steps.getValue(step.id)
            val next = followUp(current.plan, step.id)
            if (step.kind != Kind.PASSIVE || state.status != Status.DONE || !rings(step, current.plan) ||
                state.acknowledgedAtMs != null || (next != null && current.steps.getValue(next.id).status == Status.DONE)) null
            else ring(current, step, nowMs)
        }.sortedBy { it.endedAtMs }
    }

    fun quietlyEnded(session: Session, nowMs: Long): List<String> {
        val current = SessionEngine.advance(session, nowMs)
        return current.plan.steps.filter { step ->
            val state = current.steps.getValue(step.id)
            step.kind == Kind.PASSIVE && state.status == Status.DONE &&
                state.acknowledgedAtMs == null && !rings(step, current.plan)
        }.sortedBy { current.steps.getValue(it.id).endedAtMs }.map { it.id }
    }

    /** Active warning windows stay audible even after the original timer was silenced. */
    fun holdWarnings(session: Session, nowMs: Long): List<Ring> {
        val current = SessionEngine.advance(session, nowMs)
        return current.plan.steps.filter { step ->
            val state = current.steps.getValue(step.id)
            val next = followUp(current.plan, step.id)
            val holdAt = holdAt(current, step)
            step.kind == Kind.PASSIVE && state.status == Status.DONE && next != null &&
                current.steps.getValue(next.id).status != Status.DONE && holdAt != null &&
                nowMs >= holdAt && nowMs - holdAt < 30_000L &&
                (state.acknowledgedAtMs == null || state.acknowledgedAtMs < holdAt)
        }.map { ring(current, it, nowMs) }
    }

    fun soundOn(session: Session, nowMs: Long): Boolean {
        if (holdWarnings(session, nowMs).isNotEmpty()) return true
        val oldest = ringing(session, nowMs).firstOrNull() ?: return false
        val elapsed = nowMs - oldest.endedAtMs
        // At three minutes the continuous ring stops; the first repeat starts at four.
        return elapsed >= 0 && (elapsed < 180_000L ||
            (elapsed >= 240_000L && elapsed % 60_000L < 10_000L))
    }

    fun alarms(session: Session, nowMs: Long): List<AlarmAt> {
        val current = SessionEngine.advance(session, nowMs)
        val alarms = mutableListOf<AlarmAt>()
        current.plan.steps.filter { it.kind == Kind.PASSIVE }.forEach { step ->
            val state = current.steps.getValue(step.id)
            if (state.status == Status.RUNNING) {
                alarms += AlarmAt(step.id, Simulator.endMs(current, step), AlarmKind.TIMER_END)
            }
            val next = followUp(current.plan, step.id)
            val holdAt = holdAt(current, step)
            if (state.status == Status.DONE && next != null && current.steps.getValue(next.id).status != Status.DONE &&
                holdAt != null && holdAt > nowMs) {
                alarms += AlarmAt(step.id, holdAt, AlarmKind.HOLD_WARNING)
            }
        }
        ringing(current, nowMs).firstOrNull()?.let { oldest ->
            val elapsed = nowMs - oldest.endedAtMs
            if (elapsed >= 180_000L) {
                alarms += AlarmAt(oldest.stepId, oldest.endedAtMs + (elapsed / 60_000L + 1) * 60_000L,
                    AlarmKind.RING_RESUME)
            }
        }
        return alarms.sortedBy { it.atMs }
    }

    private fun holdAt(session: Session, step: Step): Long? {
        val ended = session.steps.getValue(step.id).endedAtMs ?: return null
        return step.maxHoldSec?.let { ended + it.toLong() * 1000L }
    }

    private fun ring(session: Session, step: Step, nowMs: Long): Ring {
        val next = followUp(session.plan, step.id)
        return Ring(step.id, requireNotNull(session.steps.getValue(step.id).endedAtMs), next?.id,
            next?.interrupt == true, holdAt(session, step)?.let { nowMs >= it } == true)
    }
}
