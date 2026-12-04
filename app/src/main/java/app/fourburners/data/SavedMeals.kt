package app.fourburners.data

import app.fourburners.model.SavedMeal
import app.fourburners.model.Status
import app.fourburners.model.StepState
import app.fourburners.parse.PlanValidator
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

interface SavedMealsRepository {
    val meals: StateFlow<List<SavedMeal>>
    val readError: String? get() = null
    fun save(meal: SavedMeal)
    fun delete(id: String)
}

/** Separate from session.json: closing, replacing and ending a cook cannot remove kept meals. */
class SavedMeals(dir: File) : SavedMealsRepository {
    private val file = AtomicJsonFile(File(dir, "meals.json"))
    private val json = Json { ignoreUnknownKeys = true }
    override var readError: String? = null
        private set
    private val mutable = MutableStateFlow(load())
    override val meals = mutable.asStateFlow()

    private fun load(): List<SavedMeal> = try {
        val saved = file.read()?.let { json.decodeFromString<List<SavedMeal>>(it) }.orEmpty()
        require(saved.map { it.id }.distinct().size == saved.size)
        saved.forEach(::validate)
        saved.sortedByDescending { it.savedAtMs }
    } catch (_: Exception) {
        // Preserve the file and refuse mutations rather than overwrite a damaged archive.
        readError = "Saved meals couldn't be loaded. Your saved file has been kept."
        emptyList()
    }

    @Synchronized override fun save(meal: SavedMeal) {
        check(readError == null) { readError.orEmpty() }
        validate(meal)
        write((mutable.value.filterNot { it.id == meal.id } + meal).sortedByDescending { it.savedAtMs })
    }

    @Synchronized override fun delete(id: String) {
        check(readError == null) { readError.orEmpty() }
        write(mutable.value.filterNot { it.id == id })
    }

    private fun write(next: List<SavedMeal>) {
        file.write(json.encodeToString(next))
        mutable.value = next
    }

    private fun validate(meal: SavedMeal) {
        val session = meal.session
        require(meal.id.isNotBlank() && meal.name.isNotBlank())
        require(PlanValidator.validate(session.plan).isEmpty())
        require(session.steps.keys == session.plan.steps.map { it.id }.toSet())
        if (meal.isPlan) {
            require(session.startedAtMs == 0L && session.slipSec == 0 && session.undo == null)
            require(session.steps.values.all { it == StepState() })
        } else require(session.steps.values.all {
            it.status == Status.DONE && it.startedAtMs != null && it.endedAtMs != null &&
                it.startedAtMs >= session.startedAtMs && it.endedAtMs >= it.startedAtMs
        })
        require(meal.scales.all { (id, servings) ->
            session.plan.recipes.any { it.id == id } && servings.isFinite() && servings > 0
        })
    }
}
