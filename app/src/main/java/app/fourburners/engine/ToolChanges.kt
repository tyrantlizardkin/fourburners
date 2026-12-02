package app.fourburners.engine

import app.fourburners.model.Session
import app.fourburners.model.Status
import app.fourburners.model.Tool

data class ToolChange(val atMs: Long, val tool: Tool, val state: String, val stepId: String)

/** The Kitchen screen's "Coming up": where the projection next changes a tool's state (§9.6). */
object ToolChanges {
    fun upcoming(session: Session, nowMs: Long, limit: Int = 3): List<ToolChange> {
        val current = SessionEngine.advance(session, nowMs)
        val ends = SessionEngine.project(current, nowMs).associate { it.stepId to it.endMs }
        val tools = current.plan.tools.associateBy { it.id }
        val states = SessionEngine.toolStates(current, nowMs).associate { it.tool.id to it.state }.toMutableMap()
        val result = mutableListOf<ToolChange>()
        // Stable sort: plan order settles transitions that land on the same millisecond.
        current.plan.steps.filter { current.steps.getValue(it.id).status != Status.DONE }
            .sortedBy { ends.getValue(it.id) }
            .forEach { step ->
                for (use in step.tools) {
                    val leaves = use.leaves ?: continue
                    val tool = tools[use.id] ?: continue
                    if (states[tool.id] == leaves) continue
                    states[tool.id] = leaves
                    result += ToolChange(ends.getValue(step.id), tool, leaves, step.id)
                }
            }
        return result.take(limit.coerceAtLeast(0))
    }
}
