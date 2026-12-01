package app.fourburners.engine

import app.fourburners.model.Kind
import app.fourburners.model.Session
import app.fourburners.model.Status
import app.fourburners.model.Tool

data class ToolNow(val tool: Tool, val state: String, val occupiedBy: List<String>, val freeAtMs: Long?)
enum class IngredientState { IDLE, IN_USE, DONE }

/** Derived reference data; it never changes the session or reads a wall clock. */
internal object EngineQueries {
    fun toolStates(session: Session, nowMs: Long): List<ToolNow> {
        val current = SessionEngine.advance(session, nowMs)
        val projection = SessionEngine.project(current, nowMs).associateBy { it.stepId }
        return current.plan.tools.map { tool ->
            val occupied = current.plan.steps.filter { step ->
                current.steps.getValue(step.id).status == Status.RUNNING && step.tools.any { it.id == tool.id }
            }.map { it.id }
            ToolNow(tool, stateOf(current, tool), occupied,
                occupied.maxOfOrNull { projection.getValue(it).endMs })
        }
    }

    fun toolWarning(session: Session, stepId: String): String? {
        val step = session.plan.steps.firstOrNull { it.id == stepId } ?: return null
        return step.tools.firstNotNullOfOrNull { use ->
            val tool = session.plan.tools.first { it.id == use.id }
            val actual = stateOf(session, tool)
            if (tool.count == 1 && use.needs != null && use.needs != actual)
                "${tool.name} is '$actual'. This step expects '${use.needs}'."
            else null
        }
    }

    private fun stateOf(session: Session, tool: Tool): String {
        if (tool.count > 1) return ""
        // Plan order breaks ties consistently when multiple transitions share an event time.
        return session.plan.steps.withIndex().filter { (_, step) ->
            session.steps.getValue(step.id).status == Status.DONE &&
                step.tools.any { it.id == tool.id && it.leaves != null }
        }.maxWithOrNull(compareBy<IndexedValue<app.fourburners.model.Step>> {
            session.steps.getValue(it.value.id).endedAtMs
        }.thenBy { it.index })?.value?.tools?.first { it.id == tool.id }?.leaves ?: tool.initial
    }

    fun ingredientStates(session: Session, recipeId: String): Map<String, IngredientState> {
        val recipe = session.plan.recipes.firstOrNull { it.id == recipeId } ?: return emptyMap()
        return recipe.ingredients.mapNotNull { ingredient ->
            val id = ingredient.id ?: return@mapNotNull null
            val uses = session.plan.steps.filter { it.recipe == recipeId && id in it.uses }
            val state = when {
                uses.any { it.kind == Kind.ACTIVE && session.steps.getValue(it.id).status == Status.RUNNING } -> IngredientState.IN_USE
                uses.isNotEmpty() && uses.all {
                    val status = session.steps.getValue(it.id).status
                    status == Status.DONE || (it.kind == Kind.PASSIVE && status == Status.RUNNING)
                } -> IngredientState.DONE
                else -> IngredientState.IDLE
            }
            id to state
        }.toMap()
    }
}
