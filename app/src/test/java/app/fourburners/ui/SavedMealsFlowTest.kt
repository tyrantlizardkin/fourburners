package app.fourburners.ui

import app.fourburners.*
import app.fourburners.data.*
import app.fourburners.engine.SessionEngine
import app.fourburners.model.*
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SavedMealsFlowTest {
    @get:Rule val folder = TemporaryFolder()
    private var now = at(3200)
    private val completed get() = drive(SessionEngine.start(reference(), T0), 3200)
    private class MemorySession(var saved: Session?) : SessionRepository {
        override fun load() = saved
        override fun save(session: Session) { saved = session }
        override fun clear() { saved = null }
    }
    private fun model(store: MemorySession = MemorySession(completed), archive: SavedMealsRepository = SavedMeals(folder.root)) =
        AppViewModel(SessionController(store, clock = { now }), Settings(folder.root), archive) { now }

    @Test fun `save imported preview before cooking keeps unstarted plan and chosen servings`() {
        val store = MemorySession(null)
        val vm = model(store)
        vm.importText(referenceText())
        vm.openRecipe("r"); vm.stepServings("r", 1); vm.closeRecipe()
        val scales = vm.state.value.previewScales
        vm.saveImportedMeal()
        val meal = SavedMeals(folder.root).meals.value.single()
        assertTrue(meal.isPlan)
        assertEquals(reference(), meal.session.plan)
        assertEquals(scales, meal.scales)
        assertEquals(0L, meal.session.startedAtMs)
        assertEquals(0, meal.session.slipSec)
        assertNull(meal.session.undo)
        assertTrue(meal.session.steps.values.all { it == StepState() })
        assertNull(store.saved)
        assertTrue(vm.settings!!.data.value.scales.isEmpty())
        assertEquals(Screen.SavedMeal(meal.id), vm.state.value.screen)
        vm.tick()
        assertEquals(Screen.SavedMeal(meal.id), vm.state.value.screen)
        vm.openRecipe("r"); vm.stepServings("r", 1); vm.closeRecipe()
        assertEquals(meal, SavedMeals(folder.root).meals.value.single())
        now = at(10000)
        vm.cookSavedMeal(meal.id); vm.startCooking()
        assertEquals(now, store.saved!!.startedAtMs)
        assertEquals(scales, vm.settings.data.value.scales)
        assertEquals(meal, SavedMeals(folder.root).meals.value.single())
        val current = store.saved
        vm.deleteSavedMeal(meal.id)
        assertEquals(current, store.saved)
    }

    @Test fun `save imported plan leaves active cook and settings intact and replay asks replacement`() {
        now = T0
        val current = SessionEngine.start(reference(), now)
        val store = MemorySession(current)
        val vm = model(store)
        vm.settings!!.update { it.copy(scales = mapOf("r" to 6.0)) }
        vm.importText(referenceText()); vm.saveImportedMeal()
        val meal = SavedMeals(folder.root).meals.value.single()
        assertEquals(current, store.saved)
        assertEquals(current, vm.state.value.session)
        assertEquals(mapOf("r" to 6.0), vm.settings.data.value.scales)
        vm.cookSavedMeal(meal.id); vm.startCooking()
        assertTrue(vm.state.value.confirmReplacement)
        assertEquals(current, store.saved)
        vm.cancelImport()
        assertEquals(Screen.SavedMeal(meal.id), vm.state.value.screen)
    }

    @Test fun `failed imported save retains preview servings active cook and settings`() {
        now = T0
        val current = SessionEngine.start(reference(), now)
        val store = MemorySession(current)
        val broken = object : SavedMealsRepository {
            override val meals = MutableStateFlow<List<SavedMeal>>(emptyList())
            override fun save(meal: SavedMeal) { throw IOException("disk full") }
            override fun delete(id: String) { throw IOException("disk full") }
        }
        val vm = model(store, broken)
        vm.settings!!.update { it.copy(scales = mapOf("r" to 6.0)) }
        vm.importText(referenceText())
        vm.openRecipe("r"); vm.stepServings("r", 1); vm.closeRecipe()
        val preview = vm.state.value
        vm.saveImportedMeal()
        assertEquals(preview.copy(mealError = vm.state.value.mealError), vm.state.value)
        assertNotNull(vm.state.value.mealError)
        assertEquals(current, store.saved)
        assertEquals(mapOf("r" to 6.0), vm.settings.data.value.scales)
        assertTrue(broken.meals.value.isEmpty())
    }

    @Test fun `invalid imports and absent previews cannot be saved`() {
        val vm = model(MemorySession(null))
        vm.saveImportedMeal()
        vm.importText("invalid"); vm.saveImportedMeal()
        assertTrue(SavedMeals(folder.root).meals.value.isEmpty())
    }

    @Test fun `close asks and dismissing retains the completed cook`() {
        val vm = model()
        vm.requestCloseCompleted()
        assertTrue(vm.state.value.showSaveMealPrompt)
        now += 1000; vm.tick()
        assertTrue(vm.state.value.showSaveMealPrompt)
        vm.dismissSaveMeal()
        assertFalse(vm.state.value.showSaveMealPrompt)
        assertEquals(Screen.Done, vm.state.value.screen)
        assertEquals(completed, vm.state.value.session)
        assertTrue(SavedMeals(folder.root).meals.value.isEmpty())
    }

    @Test fun `discard clears only the current cook`() {
        val store = MemorySession(completed)
        val vm = model(store)
        vm.requestCloseCompleted()
        vm.discardCompleted()
        assertNull(store.saved)
        assertEquals(Screen.Empty, vm.state.value.screen)
        assertTrue(SavedMeals(folder.root).meals.value.isEmpty())
    }

    @Test fun `save keeps chosen servings and actual times before clearing the cook`() {
        val store = MemorySession(completed)
        val vm = model(store)
        vm.settings!!.update { it.copy(scales = mapOf("r" to 6.0)) }
        vm.requestCloseCompleted()
        vm.saveCompletedMeal("  Sunday dinner  ", "  More time for chicken  ")
        assertNull(store.saved)
        val meal = SavedMeals(folder.root).meals.value.single()
        assertEquals("Sunday dinner", meal.name)
        assertEquals("More time for chicken", meal.note)
        assertEquals(completed.copy(undo = null), meal.session)
        assertEquals(mapOf("r" to 6.0), meal.scales)
        assertTrue(vm.settings.data.value.scales.isEmpty())
        assertEquals(Screen.Empty, vm.state.value.screen)
    }

    @Test fun `failed save retains the cook and prompt for retry`() {
        val store = MemorySession(completed)
        val broken = object : SavedMealsRepository {
            override val meals = MutableStateFlow<List<SavedMeal>>(emptyList())
            override fun save(meal: SavedMeal) { throw IOException("disk full") }
            override fun delete(id: String) { throw IOException("disk full") }
        }
        val vm = model(store, broken)
        vm.requestCloseCompleted()
        vm.saveCompletedMeal("Dinner", "")
        assertEquals(completed, store.saved)
        assertTrue(vm.state.value.showSaveMealPrompt)
        assertNotNull(vm.state.value.mealError)
    }

    @Test fun `unfinished cooks do not offer saving and end normally`() {
        now = T0
        val store = MemorySession(SessionEngine.start(reference(), T0))
        val vm = model(store)
        vm.requestCloseCompleted()
        assertFalse(vm.state.value.showSaveMealPrompt)
        vm.saveCompletedMeal("Incomplete", "")
        assertTrue(SavedMeals(folder.root).meals.value.isEmpty())
        assertNotNull(store.saved)
        vm.onSessionFinished()
        assertNull(store.saved)
    }

    private fun save(vm: AppViewModel): SavedMeal {
        vm.requestCloseCompleted(); vm.saveCompletedMeal("Dinner", "Nice combination")
        return SavedMeals(folder.root).meals.value.single()
    }

    @Test fun `saved references survive ticks and return to the meal`() {
        val vm = model()
        val meal = save(vm)
        vm.openSavedMeals(); vm.openSavedMeal(meal.id); vm.tick()
        assertEquals(Screen.SavedMeal(meal.id), vm.state.value.screen)
        vm.openRecipe("r"); vm.tick()
        assertEquals(Screen.Recipe("r", Screen.SavedMeal(meal.id)), vm.state.value.screen)
        vm.stepServings("r", 1)
        assertTrue(vm.settings!!.data.value.scales.isEmpty())
        assertTrue(SavedMeals(folder.root).meals.value.single().scales.isEmpty())
        vm.closeRecipe()
        assertEquals(Screen.SavedMeal(meal.id), vm.state.value.screen)
        assertNull(vm.state.value.session)
    }

    @Test fun `cook again preserves servings but starts a new session`() {
        val vm = model()
        vm.settings!!.update { it.copy(scales = mapOf("r" to 6.0)) }
        val meal = save(vm)
        now = at(10000)
        vm.cookSavedMeal(meal.id)
        assertEquals(Screen.Import, vm.state.value.screen)
        assertNull(vm.state.value.session)
        assertEquals(mapOf("r" to 6.0), vm.state.value.previewScales)
        vm.startCooking()
        assertEquals(now, vm.state.value.session!!.startedAtMs)
        assertTrue(vm.state.value.session!!.steps.values.none { it.status == Status.DONE })
        assertEquals(mapOf("r" to 6.0), vm.settings.data.value.scales)
        assertEquals(meal, SavedMeals(folder.root).meals.value.single())
    }

    @Test fun `cancel replay returns to saved meal and retains a current cook`() {
        val archive = SavedMeals(folder.root)
        val initial = model(archive = archive)
        val meal = save(initial)
        now = at(10000)
        val current = SessionEngine.start(reference(), now)
        val store = MemorySession(current)
        val vm = model(store, archive)
        vm.openSavedMeals(); vm.openSavedMeal(meal.id); vm.tick()
        assertEquals(Screen.SavedMeal(meal.id), vm.state.value.screen)
        vm.cookSavedMeal(meal.id); vm.startCooking()
        assertTrue(vm.state.value.confirmReplacement)
        assertEquals(current, store.saved)
        vm.cancelImport(); vm.tick()
        assertEquals(Screen.SavedMeal(meal.id), vm.state.value.screen)
        assertEquals(current, store.saved)
    }

    @Test fun `deleting an archive leaves the active cook untouched`() {
        val vm = model()
        val meal = save(vm)
        now = at(10000)
        vm.cookSavedMeal(meal.id); vm.startCooking()
        val current = vm.state.value.session
        vm.openSavedMeals(); vm.openSavedMeal(meal.id)
        vm.deleteSavedMeal(meal.id)
        assertEquals(Screen.SavedMeals, vm.state.value.screen)
        assertEquals(current, vm.state.value.session)
        assertTrue(SavedMeals(folder.root).meals.value.isEmpty())
    }
}
