package app.fourburners.data

import app.fourburners.*
import app.fourburners.engine.SessionEngine
import app.fourburners.model.SavedMeal
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import app.fourburners.model.Session
import app.fourburners.model.StepState

class SavedMealsTest {
    @get:Rule val folder = TemporaryFolder()
    private fun meal(id: String = "one", at: Long = at(3200)) = SavedMeal(
        id, "Sunday dinner", "Give the chicken five more minutes", at,
        drive(SessionEngine.start(reference(), T0), 3200).copy(undo = null), mapOf("r" to 6.0))

    @Test fun `uncooked archive roundtrip has no invented cook times`() {
        val pending = Session(reference(), 0L, reference().steps.associate { it.id to StepState() }, 0)
        val json = Json { ignoreUnknownKeys = true }
        val encoded = json.encodeToString(meal().copy(session = pending))
        val saved = json.decodeFromString<SavedMeal>(encoded.dropLast(1) + ",\"isPlan\":true}")
        SavedMeals(folder.root).save(saved)
        assertEquals(listOf(saved), SavedMeals(folder.root).meals.value)
        assertTrue(SavedMeals(folder.root).meals.value.single().session.steps.values.all { it == StepState() })
        assertTrue(saved.isPlan)
    }

    @Test fun `old archive without plan flag remains completed history`() {
        val saved = meal()
        File(folder.root, "meals.json").writeText(Json.encodeToString(listOf(saved)))
        val loaded = SavedMeals(folder.root).meals.value.single()
        assertFalse(loaded.isPlan)
        assertEquals(saved, loaded)
    }

    @Test fun `uncooked entries reject every recorded cook field`() {
        val pending = Session(reference(), 0L, reference().steps.associate { it.id to StepState() }, 0)
        val saved = meal().copy(session = pending, isPlan = true)
        val store = SavedMeals(folder.root)
        val step = pending.steps.keys.first()
        listOf(pending.copy(startedAtMs = T0), pending.copy(slipSec = 1),
            pending.copy(undo = meal().session.undo ?: app.fourburners.model.UndoPoint(step, T0, pending.steps, 0)),
            pending.copy(steps = pending.steps + (step to StepState(startedAtMs = T0))),
            pending.copy(steps = pending.steps + (step to StepState(extraSec = 60))),
            pending.copy(steps = pending.steps + (step to StepState(acknowledgedAtMs = T0))))
            .forEach { invalid -> assertThrows(IllegalArgumentException::class.java) { store.save(saved.copy(session = invalid)) } }
        assertTrue(store.meals.value.isEmpty())
    }

    @Test fun `archive roundtrip preserves the plan servings and actual cook`() {
        val saved = meal()
        SavedMeals(folder.root).save(saved)
        assertEquals(listOf(saved), SavedMeals(folder.root).meals.value)
    }

    @Test fun `newest first and retries update rather than duplicate`() {
        val store = SavedMeals(folder.root)
        store.save(meal("older", at(3200)))
        store.save(meal("newer", at(4000)))
        store.save(meal("older", at(3200)).copy(note = "updated"))
        assertEquals(listOf("newer", "older"), store.meals.value.map { it.id })
        assertEquals("updated", store.meals.value.last().note)
        store.delete("newer")
        assertEquals(listOf("older"), SavedMeals(folder.root).meals.value.map { it.id })
    }

    @Test fun `interrupted replacement restores the archive backup`() {
        val saved = meal()
        SavedMeals(folder.root).save(saved)
        File(folder.root, "meals.json").renameTo(File(folder.root, "meals.json.bak"))
        File(folder.root, "meals.json").writeText("broken")
        assertEquals(listOf(saved), SavedMeals(folder.root).meals.value)
    }

    @Test fun `corrupt archive is preserved and cannot be overwritten`() {
        val file = File(folder.root, "meals.json").apply { writeText("broken") }
        val store = SavedMeals(folder.root)
        assertNotNull(store.readError)
        assertThrows(IllegalStateException::class.java) { store.save(meal()) }
        assertEquals("broken", file.readText())
    }

    @Test fun `unfinished sessions cannot be archived`() {
        val store = SavedMeals(folder.root)
        assertThrows(IllegalArgumentException::class.java) {
            store.save(meal().copy(session = SessionEngine.start(reference(), T0)))
        }
        assertTrue(store.meals.value.isEmpty())
    }
}
