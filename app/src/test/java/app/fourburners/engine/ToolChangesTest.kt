package app.fourburners.engine

import app.fourburners.T0
import app.fourburners.at
import app.fourburners.drive
import app.fourburners.model.Kind
import app.fourburners.model.Plan
import app.fourburners.model.Step
import app.fourburners.model.Tool
import app.fourburners.model.ToolUse
import app.fourburners.reference
import org.junit.Assert.assertEquals
import org.junit.Test

class ToolChangesTest {
    @Test fun `next three tool changes come from the projection`() {
        val s = drive(SessionEngine.start(reference(), T0), 800)
        val changes = ToolChanges.upcoming(s, at(800))
        assertEquals(listOf(
            Triple("Rice pot", "rice and stock", at(1235)),
            Triple("Blanching pot", "heating water", at(1850)),
            Triple("Blanching pot", "boiling water", at(2330)),
        ), changes.map { Triple(it.tool.name, it.state, it.atMs) })
        assertEquals(listOf("r2", "b_pot", "b_boil"), changes.map { it.stepId })
    }

    @Test fun `limit bounds the list and a finished cook has none`() {
        val start = SessionEngine.start(reference(), T0)
        assertEquals(1, ToolChanges.upcoming(start, T0, limit = 1).size)
        assertEquals("heating", ToolChanges.upcoming(start, T0, limit = 1).single().state)
        assertEquals(emptyList<ToolChange>(), ToolChanges.upcoming(drive(start, 3170), at(3170)))
    }

    @Test fun `a slipping cook moves the changes later`() {
        val s = drive(SessionEngine.start(reference(), T0), 800, late = mapOf("c1" to 180))
        assertEquals(at(1235 + 180), ToolChanges.upcoming(s, at(800)).first { it.tool.id == "ricepot" }.atMs)
    }

    @Test fun `a step that leaves the state as it is does not count`() {
        fun step(id: String, start: Int, leaves: String) = Step(id, kind = Kind.ACTIVE, title = id,
            durationSec = 10, plannedStartSec = start, tools = listOf(ToolUse("pot", leaves = leaves)))
        val plan = Plan(1, tools = listOf(Tool("pot", "Pot")), recipes = emptyList(),
            steps = listOf(step("A", 0, "clean"), step("B", 10, "dirty"), step("C", 20, "dirty")))
        assertEquals(listOf("B"), ToolChanges.upcoming(SessionEngine.start(plan, T0), T0).map { it.stepId })
    }
}
