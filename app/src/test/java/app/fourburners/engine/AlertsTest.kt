package app.fourburners.engine

import app.fourburners.*
import app.fourburners.model.*
import org.junit.Assert.*
import org.junit.Test

class AlertsTest {
    private fun roast() = drive(SessionEngine.start(reference(), T0), 2875)
    private fun isolated(hold: Int? = null, followUp: Boolean = true): Session {
        val timer = Step("timer", kind = Kind.PASSIVE, title = "Timer", durationSec = 10,
            plannedStartSec = 0, maxHoldSec = hold)
        val next = Step("next", kind = Kind.ACTIVE, title = "Follow up", durationSec = 10,
            plannedStartSec = 10, after = listOf("timer"), interrupt = true)
        return SessionEngine.advance(SessionEngine.start(Plan(1, recipes = emptyList(),
            steps = if (followUp) listOf(timer, next) else listOf(timer)), T0), at(10))
    }

    @Test fun `roast rings until acknowledged with interrupt follow up`() {
        val s = roast()
        val ring = Alerts.ringing(s, at(2875)).single { it.stepId == "c2" }
        assertEquals("c3", ring.followUpId)
        assertTrue(ring.followUpIsInterrupt)
        assertFalse(Alerts.ringing(SessionEngine.acknowledge(s, "c2", at(2875)), at(2875)).any { it.stepId == "c2" })
    }

    @Test fun `finishing follow up or reopening timer stops ring`() {
        val s = isolated()
        assertTrue(Alerts.ringing(SessionEngine.done(s, "next", at(11)), at(11)).isEmpty())
        assertTrue(Alerts.ringing(SessionEngine.extend(s, "timer", 60, at(11)), at(11)).isEmpty())
    }

    @Test fun `long hold without follow up posts quiet notification once acknowledged`() {
        val s = isolated(600, false)
        assertTrue(Alerts.ringing(s, at(11)).isEmpty())
        assertEquals(listOf("timer"), Alerts.quietlyEnded(s, at(11)))
        assertTrue(Alerts.quietlyEnded(SessionEngine.acknowledge(s, "timer", at(11)), at(11)).isEmpty())
    }

    @Test fun `ring without safe hold still rings with no follow up`() {
        assertEquals("timer", Alerts.ringing(isolated(null, false), at(11)).single().stepId)
    }

    @Test fun `continuous then minute cadence is measured from timer end`() {
        val s = isolated()
        assertTrue(Alerts.soundOn(s, at(10 + 179)))
        assertFalse(Alerts.soundOn(s, at(10 + 180)))
        assertFalse(Alerts.soundOn(s, at(10 + 185)))
        assertTrue(Alerts.soundOn(s, at(10 + 240)))
        assertTrue(Alerts.soundOn(s, at(10 + 245)))
        assertFalse(Alerts.soundOn(s, at(10 + 255)))
    }

    @Test fun `hold warning sounds even after acknowledgement but only once`() {
        val s = SessionEngine.acknowledge(isolated(120), "timer", at(11))
        assertTrue(Alerts.soundOn(s, at(135)))
        assertFalse(Alerts.soundOn(s, at(165)))
        assertTrue(Alerts.ringing(isolated(120), at(135)).single().holdPassed)
        assertFalse(Alerts.ringing(isolated(120), at(110)).single().holdPassed)
    }

    @Test fun `alarm set includes active timer and future hold warning`() {
        val s = drive(SessionEngine.start(reference(), T0), 800)
        assertEquals(listOf(AlarmAt("c2", at(2870), AlarmKind.TIMER_END)), Alerts.alarms(s, at(800)))
        val held = SessionEngine.acknowledge(isolated(120), "timer", at(11))
        assertEquals(listOf(AlarmAt("timer", at(130), AlarmKind.HOLD_WARNING)), Alerts.alarms(held, at(11)))
    }

    @Test fun `resume boundary is strictly future and completion cancels hold`() {
        val s = isolated(120)
        assertEquals(at(250), Alerts.alarms(s, at(195)).single { it.kind == AlarmKind.RING_RESUME }.atMs)
        assertEquals(at(250), Alerts.alarms(s, at(190)).single { it.kind == AlarmKind.RING_RESUME }.atMs)
        assertTrue(Alerts.alarms(SessionEngine.done(s, "next", at(11)), at(11)).isEmpty())
    }

    @Test fun `safe terminal timer has no later hold warning`() {
        val s = isolated(600, false)
        assertTrue(Alerts.alarms(s, at(11)).isEmpty())
        assertTrue(Alerts.holdWarnings(s, at(615)).isEmpty())
        assertFalse(Alerts.soundOn(s, at(615)))
    }

    @Test fun `silence during hold warning stops resumed sound`() {
        val beforeHold = SessionEngine.acknowledge(isolated(120), "timer", at(11))
        assertTrue(Alerts.soundOn(beforeHold, at(135)))
        val silenced = SessionEngine.acknowledge(beforeHold, "timer", at(135))
        assertEquals(at(135), silenced.steps.getValue("timer").acknowledgedAtMs)
        assertTrue(Alerts.holdWarnings(silenced, at(135)).isEmpty())
        assertFalse(Alerts.soundOn(silenced, at(135)))
        assertFalse(Alerts.soundOn(silenced, at(140)))
        assertEquals(silenced, SessionEngine.acknowledge(silenced, "timer", at(136)))
    }

    @Test fun `repeat silence outside active hold warning is a no op`() {
        val s = SessionEngine.acknowledge(isolated(120), "timer", at(11))
        assertEquals(s, SessionEngine.acknowledge(s, "timer", at(50)))
        assertEquals(s, SessionEngine.acknowledge(s, "timer", at(160)))
    }

    @Test fun `initial silence at hold boundary suppresses both sounds`() {
        val s = SessionEngine.acknowledge(isolated(120), "timer", at(130))
        assertTrue(Alerts.holdWarnings(s, at(130)).isEmpty())
        assertFalse(Alerts.soundOn(s, at(130)))
    }

    @Test fun `hold warning acknowledgement survives undo of unrelated work`() {
        val p = isolated(120).plan.let { plan -> plan.copy(steps = plan.steps + Step("work",
            kind = Kind.ACTIVE, title = "Work", durationSec = 125, plannedStartSec = 0)) }
        var s = SessionEngine.acknowledge(SessionEngine.start(p, T0), "timer", at(11))
        s = SessionEngine.done(s, "work", at(125))
        assertTrue(SessionEngine.canUndo(s, at(135)))
        s = SessionEngine.acknowledge(s, "timer", at(135))
        val restored = SessionEngine.undo(s, at(140))
        assertEquals(Status.RUNNING, restored.steps.getValue("work").status)
        assertEquals(at(135), restored.steps.getValue("timer").acknowledgedAtMs)
        assertTrue(Alerts.holdWarnings(restored, at(140)).isEmpty())
        assertFalse(Alerts.soundOn(restored, at(140)))
    }
}
