package app.fourburners.ui

import app.fourburners.T0
import app.fourburners.at
import app.fourburners.data.SessionController
import app.fourburners.data.SessionRepository
import app.fourburners.data.Settings
import app.fourburners.engine.SessionEngine
import app.fourburners.engine.Alerts
import app.fourburners.model.*
import app.fourburners.reference
import app.fourburners.referenceText
import app.fourburners.ui.live.VolumeKey
import app.fourburners.ui.live.VolumeKeyCapture
import kotlin.io.path.createTempDirectory
import org.junit.Assert.*
import org.junit.Test

class KitchenInputTest {
    private class MemoryStore(var saved: Session?) : SessionRepository {
        override fun load() = saved
        override fun save(session: Session) { saved = session }
        override fun clear() { saved = null }
    }
    private var now = T0
    private val settings = Settings(createTempDirectory("m5-settings").toFile().apply { deleteOnExit() })
    private val plan = Plan(1, recipes = listOf(Recipe("r", "Recipe")), steps = listOf(
        Step("main", "r", Kind.ACTIVE, "Chop", durationSec = 100, plannedStartSec = 0),
        Step("timer", "r", Kind.PASSIVE, "Simmer", durationSec = 10, plannedStartSec = 0, maxHoldSec = 10),
        Step("follow", "r", Kind.ACTIVE, "Drain", durationSec = 5, plannedStartSec = 10,
            after = listOf("timer"), interrupt = true),
    ))
    private fun model(session: Session = SessionEngine.start(plan, T0)) =
        AppViewModel(SessionController(MemoryStore(session), clock = { now }), settings, clock = { now })

    @Test fun `both key phases are consumed but only initial down acts even after route change`() {
        val capture = VolumeKeyCapture()
        var presses = 0
        assertTrue(capture.handle(VolumeKey.DOWN, true, 0, true) { presses++ })
        assertTrue(capture.handle(VolumeKey.DOWN, true, 1, true) { presses++ })
        assertTrue(capture.handle(VolumeKey.DOWN, false, 0, false) { presses++ })
        assertEquals(1, presses)
        assertFalse(capture.handle(VolumeKey.UP, true, 0, false) { presses++ })
        assertFalse(capture.handle(VolumeKey.UP, false, 0, false) { presses++ })
    }

    @Test fun `fresh press after release was lost to a dialog still acts`() {
        val capture = VolumeKeyCapture()
        var presses = 0
        capture.handle(VolumeKey.DOWN, true, 0, true) { presses++ }
        // The dialog receives the release; the next initial DOWN begins a new physical press.
        capture.handle(VolumeKey.DOWN, true, 0, true) { presses++ }
        assertEquals(2, presses)
    }

    @Test fun `volume setting and non Live routes leave cook untouched`() {
        val vm = model()
        val initial = vm.state.value.session
        settings.update { it.copy(volumeButtons = false) }
        vm.volumePress(VolumeKey.DOWN)
        assertEquals(initial, vm.state.value.session)
        settings.update { it.copy(volumeButtons = true) }
        vm.navigate(Screen.Schedule)
        vm.volumePress(VolumeKey.UP)
        assertEquals(initial, vm.state.value.session)
        vm.navigate(Screen.Live)
        vm.openTimerSheet("timer")
        vm.volumePress(VolumeKey.DOWN)
        assertEquals(initial, vm.state.value.session)
    }

    @Test fun `down silences then completes interrupt follow up rather than main step`() {
        val vm = model()
        now = at(10)
        vm.volumePress(VolumeKey.DOWN)
        assertEquals(now, vm.state.value.session!!.steps.getValue("timer").acknowledgedAtMs)
        assertEquals(Status.RUNNING, vm.state.value.session!!.steps.getValue("main").status)
        vm.volumePress(VolumeKey.DOWN)
        assertEquals(Status.DONE, vm.state.value.session!!.steps.getValue("follow").status)
        assertEquals(Status.RUNNING, vm.state.value.session!!.steps.getValue("main").status)
        assertTrue(SessionEngine.canUndo(vm.state.value.session!!, now))
    }

    @Test fun `down silences a hold warning after the original ring was acknowledged`() {
        val vm = model()
        now = at(10); vm.acknowledge("timer")
        now = at(20); vm.volumePress(VolumeKey.DOWN)
        assertEquals(now, vm.state.value.session!!.steps.getValue("timer").acknowledgedAtMs)
        assertEquals(Status.RUNNING, vm.state.value.session!!.steps.getValue("main").status)
    }

    @Test fun `restoring after Silence preserves follow up priority`() {
        val vm = model()
        now = at(10); vm.volumePress(VolumeKey.DOWN)
        val restored = model(vm.state.value.session!!)
        restored.volumePress(VolumeKey.DOWN)
        assertEquals(Status.DONE, restored.state.value.session!!.steps.getValue("follow").status)
        assertEquals(Status.RUNNING, restored.state.value.session!!.steps.getValue("main").status)
    }

    @Test fun `up extends current step and starts next early in Free`() {
        val vm = model()
        vm.volumePress(VolumeKey.UP)
        assertEquals(60, vm.state.value.session!!.steps.getValue("main").extraSec)
        val future = plan.copy(steps = listOf(plan.steps.first().copy(plannedStartSec = 100)))
        val free = model(SessionEngine.start(future, now))
        free.volumePress(VolumeKey.UP)
        assertEquals(Status.RUNNING, free.state.value.session!!.steps.getValue("main").status)
    }

    @Test fun `hint is not consumed by Empty or Import and expires after six seconds`() {
        val vm = model()
        vm.navigate(Screen.Empty); vm.onLiveVisible()
        vm.navigate(Screen.Import); vm.onLiveVisible()
        assertFalse(settings.data.value.volumeHintShown)
        vm.navigate(Screen.Live); vm.onLiveVisible()
        assertTrue(settings.data.value.volumeHintShown)
        assertEquals(at(6), vm.state.value.volumeHintUntilMs)
        now = at(5); vm.tick()
        assertNotNull(vm.state.value.volumeHintUntilMs)
        now = at(6); vm.tick()
        assertNull(vm.state.value.volumeHintUntilMs)
        vm.onLiveVisible()
        assertNull(vm.state.value.volumeHintUntilMs)
    }

    @Test fun `disabled volume controls defer the first hint until enabled`() {
        settings.update { it.copy(volumeButtons = false) }
        val vm = model()
        vm.onLiveVisible()
        assertNull(vm.state.value.volumeHintUntilMs)
        assertFalse(settings.data.value.volumeHintShown)
        settings.update { it.copy(volumeButtons = true) }
        vm.onLiveVisible()
        assertEquals(at(6), vm.state.value.volumeHintUntilMs)
    }

    @Test fun `sample completes using only volume actions for cooking input`() {
        val vm = model(SessionEngine.start(reference(), T0))
        for (sec in 0..6000) {
            now = at(sec); vm.tick()
            val session = vm.state.value.session!!
            if (vm.state.value.screen == Screen.Done) break
            if ((Alerts.ringing(session, now) + Alerts.holdWarnings(session, now)).isNotEmpty()) {
                vm.volumePress(VolumeKey.DOWN)
            } else {
                val running = session.plan.steps.filter {
                    it.kind == Kind.ACTIVE && session.steps.getValue(it.id).status == Status.RUNNING
                }
                if (running.any { SessionEngine.endMs(session, it) <= now }) vm.volumePress(VolumeKey.DOWN)
            }
        }
        assertEquals(Screen.Done, vm.state.value.screen)
        assertTrue(vm.state.value.session!!.steps.values.all { it.status == Status.DONE })
    }

    @Test fun `timer sheet uses clamped engine end and resets its four second deadline`() {
        val longTimer = plan.copy(steps = listOf(plan.steps[1].copy(durationSec = 100)))
        val vm = model(SessionEngine.start(longTimer, T0))
        now = at(60); vm.openTimerSheet("timer")
        now = at(63); vm.adjustTimer(-60)
        assertEquals(at(93), SessionEngine.endMs(vm.state.value.session!!, longTimer.steps.single()))
        now = at(66); vm.tick()
        assertNotNull(vm.state.value.timerSheet)
        now = at(67); vm.tick()
        assertNull(vm.state.value.timerSheet)
    }

    @Test fun `timer sheet closes on timer end route change and recipe navigation`() {
        val vm = model()
        vm.openTimerSheet("main")
        assertNull(vm.state.value.timerSheet)
        vm.openTimerSheet("timer")
        now = at(1); vm.openTimerRecipe()
        assertEquals(Screen.Recipe("r", Screen.Live), vm.state.value.screen)
        assertNull(vm.state.value.timerSheet)
        vm.closeRecipe(); vm.openTimerSheet("timer")
        vm.navigate(Screen.Schedule)
        assertNull(vm.state.value.timerSheet)
        vm.navigate(Screen.Live)
        now = at(8); vm.openTimerSheet("timer")
        now = at(10); vm.tick()
        assertNull(vm.state.value.timerSheet)
    }

    @Test fun `sharing and replacing a cook drops its timer controls`() {
        val vm = model()
        vm.openTimerSheet("timer")
        vm.importText(referenceText())
        assertNull(vm.state.value.timerSheet)
        vm.startCooking(); vm.replaceCooking()
        assertNull(vm.state.value.timerSheet)
    }
}
