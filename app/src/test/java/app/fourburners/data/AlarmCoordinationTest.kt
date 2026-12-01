package app.fourburners.data

import app.fourburners.*
import app.fourburners.engine.Alerts
import app.fourburners.engine.AlarmAt
import app.fourburners.engine.SessionEngine
import app.fourburners.model.Session
import org.junit.Assert.*
import org.junit.Test

class AlarmCoordinationTest {
    @Test fun `done extend undo and end keep gateway aligned with saved session`() {
        var saved: Session? = null
        var alarms = emptyList<AlarmAt>()
        var now = T0
        val store = object : SessionRepository {
            override fun load() = saved
            override fun save(session: Session) { saved = session }
            override fun clear() { saved = null }
        }
        val c = SessionController(store, AlarmGateway { s, t ->
            assertEquals(saved, s)
            alarms = s?.let { Alerts.alarms(it, t) } ?: emptyList()
        }) { now }
        c.start(reference())
        now = at(20)
        c.act { s, t -> SessionEngine.done(s, "c_on", t) }
        assertEquals(Alerts.alarms(saved!!, now), alarms)
        assertTrue(alarms.any { it.stepId == "c_pre" })
        c.act { s, t -> SessionEngine.extend(s, "c_pre", 60, t) }
        assertEquals(Alerts.alarms(saved!!, now), alarms)
        now = at(500)
        c.act { s, t -> SessionEngine.done(s, "c1", t) }
        now = at(740)
        c.act { s, t -> SessionEngine.done(s, "r1", t) }
        assertNotNull(saved!!.undo)
        now = at(745)
        c.act(SessionEngine::undo)
        assertNull(saved!!.undo)
        assertEquals(app.fourburners.model.Status.RUNNING, saved!!.steps.getValue("r1").status)
        assertEquals(Alerts.alarms(saved!!, now), alarms)
        c.end()
        assertTrue(alarms.isEmpty())
    }
}
