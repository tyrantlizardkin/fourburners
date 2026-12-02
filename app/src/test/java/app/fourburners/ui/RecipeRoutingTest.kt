package app.fourburners.ui

import app.fourburners.T0
import app.fourburners.at
import app.fourburners.data.SessionController
import app.fourburners.data.SessionRepository
import app.fourburners.data.Settings
import app.fourburners.drive
import app.fourburners.engine.SessionEngine
import app.fourburners.model.Session
import app.fourburners.reference
import app.fourburners.referenceText
import kotlin.io.path.createTempDirectory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class RecipeRoutingTest {
    private class MemoryStore(var saved: Session? = null) : SessionRepository {
        override fun load() = saved
        override fun save(session: Session) { saved = session }
        override fun clear() { saved = null }
    }

    private var now = T0
    private val settings = Settings(createTempDirectory("fourburners-settings").toFile().apply { deleteOnExit() })
    private fun model(saved: Session? = null) =
        AppViewModel(SessionController(MemoryStore(saved), clock = { now }), settings) { now }
    private fun cooking(sec: Int = 300): AppViewModel {
        now = at(sec)
        return model(drive(SessionEngine.start(reference(), T0), sec))
    }

    @Test fun `a recipe card opens over Live, survives ticks and returns to Live`() {
        val vm = cooking()
        vm.openRecipe("r")
        assertEquals(Screen.Recipe("r", Screen.Live), vm.state.value.screen)
        now = at(301); vm.tick()
        assertEquals(Screen.Recipe("r", Screen.Live), vm.state.value.screen)
        vm.done("c1")
        assertEquals(Screen.Recipe("r", Screen.Live), vm.state.value.screen)
        vm.closeRecipe()
        assertEquals(Screen.Live, vm.state.value.screen)
    }

    @Test fun `a recipe card opened from the schedule returns to the schedule`() {
        val vm = cooking()
        vm.navigate(Screen.Schedule)
        vm.openRecipe("b")
        vm.closeRecipe()
        assertEquals(Screen.Schedule, vm.state.value.screen)
    }

    @Test fun `a recipe card opened from the import preview returns to the preview`() {
        val vm = model()
        vm.importText(referenceText())
        vm.openRecipe("c")
        assertEquals(Screen.Recipe("c", Screen.Import), vm.state.value.screen)
        vm.closeRecipe()
        assertEquals(Screen.Import, vm.state.value.screen)
        assertNotNull(vm.state.value.plan)
    }

    @Test fun `an unknown recipe does not open a card`() {
        val vm = cooking()
        vm.openRecipe("nope")
        assertEquals(Screen.Live, vm.state.value.screen)
    }

    @Test fun `a card stays open when the cook finishes and then returns to Done`() {
        val vm = cooking(3100)
        vm.openRecipe("c")
        now = at(3200); vm.tick()
        assertEquals(Screen.Recipe("c", Screen.Live), vm.state.value.screen)
        vm.closeRecipe()
        assertEquals(Screen.Done, vm.state.value.screen)
    }

    @Test fun `kitchen survives ticks and gives way to Done`() {
        val vm = cooking(3100)
        vm.navigate(Screen.Kitchen)
        now = at(3101); vm.tick()
        assertEquals(Screen.Kitchen, vm.state.value.screen)
        now = at(3200); vm.tick()
        assertEquals(Screen.Done, vm.state.value.screen)
    }

    @Test fun `servings chosen during a cook are stored per recipe and cleared at the base`() {
        val vm = cooking()
        vm.openRecipe("r")
        vm.stepServings("r", 1)
        vm.stepServings("r", 1)
        assertEquals(mapOf("r" to 5.0), settings.data.value.scales)
        vm.stepServings("r", -2)
        assertEquals(emptyMap<String, Double>(), settings.data.value.scales)
        vm.stepServings("r", -1)
        vm.resetServings("r")
        assertEquals(emptyMap<String, Double>(), settings.data.value.scales)
    }

    @Test fun `servings chosen on a preview card start with that cook`() {
        val vm = model()
        vm.importText(referenceText())
        vm.openRecipe("r")
        vm.stepServings("r", 4)
        assertEquals(mapOf("r" to 6.0), vm.state.value.previewScales)
        assertEquals(emptyMap<String, Double>(), settings.data.value.scales)
        vm.closeRecipe()
        vm.startCooking()
        assertEquals(mapOf("r" to 6.0), settings.data.value.scales)
        assertEquals(emptyMap<String, Double>(), vm.state.value.previewScales)
    }

    @Test fun `keeping the current cook drops preview servings and keeps the cook's`() {
        val vm = cooking()
        vm.openRecipe("r"); vm.stepServings("r", 1); vm.closeRecipe()
        vm.importText(referenceText())
        vm.openRecipe("r"); vm.stepServings("r", -1); vm.closeRecipe()
        assertEquals(mapOf("r" to 3.5), vm.state.value.previewScales)
        vm.cancelImport()
        assertEquals(emptyMap<String, Double>(), vm.state.value.previewScales)
        assertEquals(mapOf("r" to 4.5), settings.data.value.scales)
    }

    @Test fun `a new shared plan starts its preview servings fresh`() {
        val vm = model()
        vm.importText(referenceText())
        vm.openRecipe("r"); vm.stepServings("r", 1)
        vm.importText(referenceText())
        assertEquals(Screen.Import, vm.state.value.screen)
        assertEquals(emptyMap<String, Double>(), vm.state.value.previewScales)
    }
}
