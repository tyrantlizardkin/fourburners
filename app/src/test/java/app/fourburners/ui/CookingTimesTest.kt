package app.fourburners.ui

import app.fourburners.T0
import app.fourburners.at
import app.fourburners.drive
import app.fourburners.engine.SessionEngine
import app.fourburners.reference
import app.fourburners.ui.screens.formatOffset
import app.fourburners.ui.screens.formatTime
import org.junit.Assert.*
import org.junit.Test

class CookingTimesTest {
    @Test fun `planned duration includes overlap instead of summing steps`() {
        assertEquals(3170, CookingTimes.plannedSec(reference()))
    }

    @Test fun `active countdown uses actual start and extension`() {
        val session = SessionEngine.start(reference(), T0)
        val step = session.plan.steps.first { it.id == "c_on" }
        assertEquals(10, CookingTimes.remainingSec(session, step.id, at(10)))
        val extended = SessionEngine.extend(session, step.id, 60, at(10))
        assertEquals(70, CookingTimes.remainingSec(extended, step.id, at(10)))
        assertEquals(-10, CookingTimes.remainingSec(session, step.id, at(30)))
    }

    @Test fun `finished summary is stable and hands on uses actual durations`() {
        val session = drive(SessionEngine.start(reference(), T0), 3170)
        val summary = CookingTimes.summary(session)
        assertEquals(3170, summary.elapsedSec)
        assertEquals(3170, summary.plannedSec)
        assertEquals(0, summary.diffSec)
        assertEquals(session.plan.steps.filter { it.kind == app.fourburners.model.Kind.ACTIVE }
            .sumOf { it.durationSec }, summary.activeSec)
        assertEquals(summary.elapsedSec - summary.activeSec, summary.freeSec)
    }

    @Test fun `duration formatting pads seconds and labels short durations`() {
        assertEquals("1:05", formatTime(65))
        assertEquals("20 s", formatTime(20))
        assertEquals("0 s", formatTime(0))
        assertEquals("−1:05", formatTime(-65))
        assertEquals("1:05", formatOffset(65))
        assertEquals("0:00", formatOffset(0))
    }
}
