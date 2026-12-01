package app.fourburners.data

import app.fourburners.*
import app.fourburners.engine.SessionEngine
import app.fourburners.model.Session
import org.junit.Assert.*
import org.junit.Test

class SessionControllerTest {
    private class Store(var value: Session? = null) : SessionRepository {
        var saves = 0
        override fun load() = value
        override fun save(session: Session) { value = session; saves++ }
        override fun clear() { value = null }
    }
    @Test fun `actions persist before rescheduling and unchanged ticks do not write`() {
        val store = Store()
        var now = T0
        var calls = 0
        val c = SessionController(store, AlarmGateway { session, _ ->
            assertEquals(store.value, session)
            calls++
        }) { now }
        c.start(reference())
        val saves = store.saves
        val synced = calls
        now = at(1)
        c.refresh()
        assertEquals(saves, store.saves)
        assertEquals(synced, calls)
        now = at(180)
        c.act { s, t -> SessionEngine.done(s, "c_on", t) }
        assertEquals(saves + 1, store.saves)
        assertEquals(synced + 1, calls)
        c.end()
        assertNull(store.value)
        assertNull(c.session.value)
    }
    @Test fun `restoring catches up passive events and syncs alarms even when unchanged`() {
        val store = Store(drive(SessionEngine.start(reference(), T0), 500))
        var synced: Session? = null
        val c = SessionController(store, AlarmGateway { s, _ -> synced = s }) { at(800) }
        assertEquals(at(740), c.session.value!!.steps.getValue("c_pre").endedAtMs)
        assertEquals(store.value, synced)
    }
    @Test fun `old and future sessions require discard choice`() {
        val store = Store(SessionEngine.start(reference(), T0))
        val c = SessionController(store) { at(13 * 3600) }
        assertTrue(c.stale)
        assertNotNull(c.session.value)
        val future = SessionController(store) { T0 - 60000 }
        assertTrue(future.stale)
    }
}
