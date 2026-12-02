package app.fourburners.ui

import app.fourburners.engine.ToolChange
import app.fourburners.engine.ToolNow
import app.fourburners.model.Session

/** Kitchen screen wording (§9.6). [time] labels a moment as elapsed or clock time (§9.9). */
object KitchenText {
    fun line(session: Session, tool: ToolNow, time: (Long) -> String): String {
        if (tool.tool.count > 1) return "${tool.occupiedBy.size} of ${tool.tool.count} in use"
        val step = session.plan.steps.firstOrNull { it.id == tool.occupiedBy.firstOrNull() } ?: return "free"
        val recipe = session.plan.recipes.firstOrNull { it.id == step.recipe }
        val who = listOfNotNull(recipe?.let { it.short ?: it.name }, step.title).joinToString(" · ")
        return tool.freeAtMs?.let { "$who, free at ${time(it)}" } ?: who
    }

    fun change(change: ToolChange, time: (Long) -> String): String =
        "${time(change.atMs)} ${change.tool.name} → ${change.state}"
}
