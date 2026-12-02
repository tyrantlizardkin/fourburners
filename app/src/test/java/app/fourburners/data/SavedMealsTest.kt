package app.fourburners.data

import app.fourburners.*
import app.fourburners.engine.SessionEngine
import app.fourburners.model.SavedMeal
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SavedMealsTest {
    @get:Rule val folder = TemporaryFolder()
    private fun meal(id: String = "one", at: Long = at(3200)) = SavedMeal(
        id, "Sunday dinner", "Give the chicken five more minutes", at,
        drive(SessionEngine.start(reference(), T0), 3200).copy(undo = null), mapOf("r" to 6.0))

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
