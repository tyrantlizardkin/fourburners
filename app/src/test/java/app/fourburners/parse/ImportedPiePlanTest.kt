package app.fourburners.parse

import app.fourburners.T0
import app.fourburners.drive
import app.fourburners.engine.SessionEngine
import app.fourburners.model.Status
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class ImportedPiePlanTest {
    private val plan get() = when (val parsed = PlanParser.parse(
        File("../plans/maple-pecan-and-pumpkin-pies.cookplan.json").readText())) {
        is ParseResult.Ok -> parsed.plan
        is ParseResult.Failed -> error(parsed.errors.joinToString("\n") { it.message })
    }

    @Test fun `pie plan validates and engine projection preserves the supplied schedule`() {
        val plan = plan
        val projection = SessionEngine.project(SessionEngine.start(plan, T0), T0).associateBy { it.stepId }
        plan.steps.forEach { step ->
            assertEquals(step.id, T0 + step.plannedStartSec * 1000L, projection.getValue(step.id).startMs)
            assertEquals(step.id, T0 + (step.plannedStartSec + step.durationSec) * 1000L,
                projection.getValue(step.id).endMs)
        }
        assertEquals(387 * 60, plan.steps.maxOf { it.plannedStartSec + it.durationSec })
        val complete = drive(SessionEngine.start(plan, T0), 387 * 60)
        assertTrue(complete.steps.values.all { it.status == Status.DONE })
    }

    @Test fun `both pies retain distinct crust ingredients and doneness checks`() {
        val plan = plan
        assertEquals(2, plan.recipes.size)
        plan.recipes.forEach { recipe ->
            assertEquals(1.25, recipe.ingredients.first { it.id == "flour" }.amount!!, 0.0)
            assertEquals(8.0, recipe.ingredients.first { it.id == "crust_butter" }.amount!!, 0.0)
            assertEquals(4.0, recipe.ingredients.first { it.id == "water" }.amount!!, 0.0)
        }
        assertTrue(plan.steps.first { it.id == "p_remove" }.detail!!.contains("200°F"))
        assertTrue(plan.steps.first { it.id == "u_remove" }.detail!!.contains("175°F"))
        assertEquals(listOf("p_tent"), plan.steps.first { it.id == "p_bake_2" }.after)
        assertEquals(listOf("u_lower"), plan.steps.first { it.id == "u_oven_cool" }.after)
    }
}
