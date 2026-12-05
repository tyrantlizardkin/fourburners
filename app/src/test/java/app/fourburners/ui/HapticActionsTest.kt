package app.fourburners.ui

import app.fourburners.T0
import app.fourburners.data.SessionController
import app.fourburners.data.SessionRepository
import app.fourburners.engine.SessionEngine
import app.fourburners.model.*
import app.fourburners.ui.live.VolumeKey
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect
import org.junit.Assert.*
import org.junit.Test

class HapticActionsTest {
    private var now = T0
    private val plan = Plan(1, recipes = listOf(Recipe("r", "Dish", servings = 4.0)), steps = listOf(
        Step("a", "r", Kind.ACTIVE, "Chop", durationSec = 60, plannedStartSec = 0),
        Step("p", "r", Kind.PASSIVE, "Rest", durationSec = 120, plannedStartSec = 60, after = listOf("a")),
    ))
    private class MemoryStore(var saved: Session?) : SessionRepository {
        override fun load() = saved
        override fun save(session: Session) { saved = session }
        override fun clear() { saved = null }
    }
    private fun model() = AppViewModel(SessionController(MemoryStore(SessionEngine.start(plan, now)), clock = { now }), clock = { now })

    @Test fun `accepted touch and volume actions emit once while ticks and rejected actions are quiet`() = runBlocking {
        val vm = model()
        val events = mutableListOf<HapticEvent>()
        val collect = launch(Dispatchers.Unconfined) { vm.hapticEvents.collect { events.add(it) } }
        try {
            vm.extend("missing", 60)
            vm.tick()
            assertTrue(events.isEmpty())
            vm.volumePress(VolumeKey.UP)
            vm.done("a")
            vm.done("a")
            vm.undo()
            vm.undo()
            assertEquals(listOf(HapticEvent.TICK, HapticEvent.CONFIRM, HapticEvent.CONFIRM), events)
        } finally { collect.cancel() }
    }

    @Test fun `servings limit rejects without a tick and preview steps emit ticks`() = runBlocking {
        val vm = model()
        vm.importText(kotlinx.serialization.json.Json.encodeToString(Plan.serializer(), plan))
        vm.openRecipe("r")
        val events = mutableListOf<HapticEvent>()
        val collect = launch(Dispatchers.Unconfined) { vm.hapticEvents.collect { events.add(it) } }
        try {
            repeat(7) { vm.stepServings("r", -1) }
            assertEquals(.5, vm.state.value.previewScales["r"]!!, 0.0)
            assertEquals(List(7) { HapticEvent.TICK }, events)
            vm.stepServings("r", -1)
            assertEquals(HapticEvent.REJECT, events.last())
            assertEquals(8, events.size)
        } finally { collect.cancel() }
    }
}
