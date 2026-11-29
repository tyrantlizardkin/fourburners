package app.fourburners.ui

import app.fourburners.T0
import app.fourburners.at
import app.fourburners.data.SessionRepository
import app.fourburners.drive
import app.fourburners.engine.SessionEngine
import app.fourburners.model.*
import app.fourburners.reference
import app.fourburners.referenceText
import org.junit.Assert.*
import org.junit.Test

class AppViewModelTest {
    private class MemoryStore(var saved: Session? = null) : SessionRepository {
        var saves = 0
        override fun load() = saved
        override fun save(session: Session) { saved = session; saves++ }
        override fun clear() { saved = null }
    }

    private var now = T0
    private fun model(store: MemoryStore = MemoryStore()) = AppViewModel(store) { now }

    @Test fun `tick advances passive timers and persists their real end time`() {
        val started = drive(SessionEngine.start(reference(), T0), 500)
        val store = MemoryStore(started)
        val vm = model(store)
        now = at(800)
        vm.tick()
        val state = vm.state.value
        assertEquals(now, state.nowMs)
        assertEquals(Status.DONE, state.session!!.steps.getValue("c_pre").status)
        assertEquals(at(740), state.session.steps.getValue("c_pre").endedAtMs)
        assertEquals(state.session, store.saved)
    }

    @Test fun `restore immediately catches up timers`() {
        val store = MemoryStore(drive(SessionEngine.start(reference(), T0), 500))
        now = at(800)
        val vm = model(store)
        assertEquals(Status.DONE, vm.state.value.session!!.steps.getValue("c_pre").status)
        assertEquals(vm.state.value.session, store.saved)
    }

    @Test fun `clock ticks without engine changes do not rewrite storage`() {
        val store = MemoryStore(SessionEngine.start(reference(), T0))
        val vm = model(store)
        val saves = store.saves
        now = at(1)
        vm.tick()
        assertEquals(now, vm.state.value.nowMs)
        assertEquals(saves, store.saves)
    }

    @Test fun `last done retains completed session until close and survives restart`() {
        val plan = Plan(1, recipes = listOf(Recipe("r", "Recipe")), steps = listOf(
            Step("a", kind = Kind.ACTIVE, title = "Finish", durationSec = 10, plannedStartSec = 0)))
        val store = MemoryStore(SessionEngine.start(plan, T0))
        val vm = model(store)
        now = at(10)
        vm.done("a")
        assertEquals(Screen.Done, vm.state.value.screen)
        assertNotNull(vm.state.value.session)
        assertEquals(vm.state.value.session, store.saved)
        now = at(100)
        val restored = model(store)
        assertEquals(Screen.Done, restored.state.value.screen)
        assertEquals(at(10), restored.state.value.session!!.steps.getValue("a").endedAtMs)
        restored.onSessionFinished()
        assertEquals(Screen.Empty, restored.state.value.screen)
        assertNull(restored.state.value.session)
        assertNull(store.saved)
        assertEquals(Screen.Empty, model(store).state.value.screen)
    }

    @Test fun `tick routes a final passive timer to done`() {
        val plan = Plan(1, recipes = listOf(Recipe("r", "Recipe")), steps = listOf(
            Step("p", kind = Kind.PASSIVE, title = "Rest", durationSec = 10, plannedStartSec = 0)))
        val store = MemoryStore(SessionEngine.start(plan, T0))
        val vm = model(store)
        now = at(20)
        vm.tick()
        assertEquals(Screen.Done, vm.state.value.screen)
        assertEquals(at(10), store.saved!!.steps.getValue("p").endedAtMs)
    }

    @Test fun `failed import preserves the cook and cancel resumes it`() {
        val session = SessionEngine.start(reference(), T0)
        val store = MemoryStore(session)
        val vm = model(store)
        vm.importText("not a plan")
        assertEquals(Screen.Import, vm.state.value.screen)
        assertTrue(vm.state.value.errors.isNotEmpty())
        assertEquals(session, store.saved)
        vm.cancelImport()
        assertEquals(Screen.Live, vm.state.value.screen)
        assertEquals(session, vm.state.value.session)
    }

    @Test fun `valid preview keeps ticking old cook without replacing preview route`() {
        val store = MemoryStore(drive(SessionEngine.start(reference(), T0), 500))
        val vm = model(store)
        vm.importText(referenceText())
        now = at(800)
        vm.tick()
        assertEquals(Screen.Import, vm.state.value.screen)
        assertNotNull(vm.state.value.plan)
        assertEquals(Status.DONE, store.saved!!.steps.getValue("c_pre").status)
        vm.cancelImport()
        assertEquals(Screen.Live, vm.state.value.screen)
        assertNull(vm.state.value.plan)
    }

    @Test fun `sample plan starts a persisted session`() {
        val store = MemoryStore()
        val vm = model(store)
        vm.importText(referenceText())
        vm.startCooking()
        assertEquals(Screen.Live, vm.state.value.screen)
        assertEquals(T0, store.saved!!.startedAtMs)
        assertEquals(18, store.saved!!.steps.size)
    }

    @Test fun `start from a preview cannot overwrite an active cook without confirmation`() {
        val existing = SessionEngine.start(reference(), T0)
        val store = MemoryStore(existing)
        val vm = model(store)
        vm.importText(referenceText())
        now = at(5)
        vm.startCooking()
        assertEquals(existing, store.saved)
        assertEquals(existing, vm.state.value.session)
        assertEquals(Screen.Import, vm.state.value.screen)
        assertTrue(vm.state.value.confirmReplacement)
        vm.cancelImport()
        assertEquals(existing, store.saved)
        assertEquals(Screen.Live, vm.state.value.screen)
        assertFalse(vm.state.value.confirmReplacement)
    }

    @Test fun `only confirmed replacement starts imported plan over current cook`() {
        val existing = SessionEngine.start(reference(), T0)
        val store = MemoryStore(existing)
        val vm = model(store)
        vm.importText(referenceText())
        now = at(5)
        vm.replaceCooking()
        assertEquals(existing, store.saved)
        vm.startCooking()
        vm.replaceCooking()
        assertEquals(at(5), store.saved!!.startedAtMs)
        assertEquals(Screen.Live, vm.state.value.screen)
        assertFalse(vm.state.value.confirmReplacement)
    }
}
