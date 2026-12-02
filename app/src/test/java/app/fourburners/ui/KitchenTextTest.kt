package app.fourburners.ui

import app.fourburners.T0
import app.fourburners.at
import app.fourburners.drive
import app.fourburners.engine.SessionEngine
import app.fourburners.engine.ToolChanges
import app.fourburners.format.Times
import app.fourburners.model.Kind
import app.fourburners.model.Plan
import app.fourburners.model.Step
import app.fourburners.model.Tool
import app.fourburners.model.ToolUse
import app.fourburners.reference
import org.junit.Assert.assertEquals
import org.junit.Test

class KitchenTextTest {
    private val offset = { ms: Long -> Times.offset(((ms - T0) / 1000L).toInt()) }
    private fun lines(sec: Int): Map<String, String> {
        val s = drive(SessionEngine.start(reference(), T0), sec)
        return SessionEngine.toolStates(s, at(sec)).associate { it.tool.id to KitchenText.line(s, it, offset) }
    }

    @Test fun `an occupied tool says who has it and until when`() {
        assertEquals("Chicken · Roast at 425°F, free at 0:47", lines(800).getValue("oven"))
    }

    @Test fun `an unoccupied tool is free`() {
        assertEquals("free", lines(800).getValue("blanchpot"))
    }

    @Test fun `a pool counts its units in use`() {
        assertEquals("0 of 2 in use", lines(800).getValue("burners"))
        assertEquals("1 of 2 in use", lines(1300).getValue("burners"))
        assertEquals("2 of 2 in use", lines(1900).getValue("burners"))
    }

    @Test fun `a shared chore has no recipe name`() {
        val plan = Plan(1, tools = listOf(Tool("board", "Cutting board")), recipes = emptyList(), steps = listOf(
            Step("wash", kind = Kind.ACTIVE, title = "Wash the board", durationSec = 60, plannedStartSec = 0,
                tools = listOf(ToolUse("board", leaves = "clean")))))
        val s = SessionEngine.start(plan, T0)
        assertEquals("Wash the board, free at 0:01",
            KitchenText.line(s, SessionEngine.toolStates(s, T0).single(), offset))
    }

    @Test fun `coming up reads time, tool, new state`() {
        val s = drive(SessionEngine.start(reference(), T0), 800)
        assertEquals("0:20 Rice pot → rice and stock",
            KitchenText.change(ToolChanges.upcoming(s, at(800)).first(), offset))
    }
}
