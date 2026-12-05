package app.fourburners.ui

import app.fourburners.engine.SessionEngine
import app.fourburners.model.*
import app.fourburners.ui.live.liveRenderState
import org.junit.Assert.*
import org.junit.Test

class LiveRenderStateTest {
    @Test fun outgoingFreeSnapshotAndAdvancedClockHaveMatchingNowStepState() {
        val plan = Plan(1, recipes = emptyList(), steps = listOf(
            Step("timer", kind = Kind.PASSIVE, title = "Wait", durationSec = 30, plannedStartSec = 0),
            Step("finish", kind = Kind.ACTIVE, title = "Finish", durationSec = 60, plannedStartSec = 30, after = listOf("timer")),
        ))
        val outgoing = SessionEngine.start(plan, 1_000_000)
        assertNull(outgoing.steps.getValue("finish").startedAtMs)
        val render = liveRenderState(outgoing, 1_030_000)
        assertEquals("finish", render.view.nowStepId)
        assertEquals(Status.RUNNING, render.session.steps.getValue("finish").status)
        assertEquals(60, CookingTimes.remainingSec(render.session, "finish", 1_030_000))
        assertEquals("timer", render.rings.single().stepId)
        assertEquals(Status.PENDING, outgoing.steps.getValue("finish").status)
    }
}
