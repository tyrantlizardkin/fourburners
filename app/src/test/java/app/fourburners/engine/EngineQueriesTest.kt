package app.fourburners.engine

import app.fourburners.*
import app.fourburners.model.*
import org.junit.Assert.*
import org.junit.Test

class EngineQueriesTest {
    @Test fun `tool states use completed transitions and projected release`() {
        val s = drive(SessionEngine.start(reference(), T0), 800)
        val tools = SessionEngine.toolStates(s, at(800)).associateBy { it.tool.id }
        assertEquals("425°F", tools.getValue("oven").state)
        assertEquals(listOf("c2"), tools.getValue("oven").occupiedBy)
        assertEquals(at(2870), tools.getValue("oven").freeAtMs)
        assertEquals("raw chicken", tools.getValue("sheetpan").state)
        assertEquals("onion", tools.getValue("board").state)
        assertEquals("clean", tools.getValue("blanchpot").state)
        assertNull(tools.getValue("blanchpot").freeAtMs)
        assertEquals("", tools.getValue("burners").state)
    }

    @Test fun `early out of order work warns without blocking`() {
        val p = Plan(1, recipes = emptyList(), tools = listOf(Tool("board", "Cutting board")), steps = listOf(
            Step("P", kind = Kind.PASSIVE, title = "Wait", durationSec = 600, plannedStartSec = 0),
            Step("A", kind = Kind.ACTIVE, title = "Prepare", durationSec = 10, plannedStartSec = 600,
                after = listOf("P"), tools = listOf(ToolUse("board", needs = "clean"))),
            Step("B", kind = Kind.ACTIVE, title = "Cut chicken", durationSec = 10, plannedStartSec = 700,
                tools = listOf(ToolUse("board", leaves = "raw chicken"))),
        ))
        var s = SessionEngine.startEarly(SessionEngine.start(p, T0), at(10))
        s = SessionEngine.done(s, "B", at(20))
        s = SessionEngine.advance(s, at(600))
        assertEquals("A", SessionEngine.view(s, at(600)).nowStepId)
        assertEquals("Cutting board is 'raw chicken'. This step expects 'clean'.", SessionEngine.toolWarning(s, "A"))
    }

    @Test fun `on plan work never warns`() {
        for (time in listOf(0, 300, 600, 800, 1000, 1300, 1800, 2340, 2700, 2880, 2950)) {
            val s = drive(SessionEngine.start(reference(), T0), time)
            SessionEngine.view(s, at(time)).nowStepId?.let { assertNull(SessionEngine.toolWarning(s, it)) }
        }
    }

    @Test fun `ingredient state follows every use rather than only first use`() {
        fun states(time: Int, recipe: String) = SessionEngine.ingredientStates(
            drive(SessionEngine.start(reference(), T0), time), recipe)
        assertTrue(states(300, "c").values.all { it == IngredientState.IN_USE })
        assertTrue(states(600, "c").values.all { it == IngredientState.DONE })
        assertEquals(IngredientState.IN_USE, states(1300, "b")["beans"])
        assertEquals(IngredientState.IDLE, states(1600, "b")["beans"])
        assertEquals(IngredientState.IDLE, states(1600, "b")["lemon"])
        assertEquals(IngredientState.DONE, states(1900, "b")["salt"])
        assertEquals(IngredientState.IN_USE, states(2400, "b")["beans"])
        assertEquals(IngredientState.IN_USE, states(2700, "b")["beans"])
        assertEquals(IngredientState.DONE, states(2900, "b")["beans"])
    }
}
